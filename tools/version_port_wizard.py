#!/usr/bin/env python3
"""Entity List HUD 版本移植向导.

一个只使用 Python 标准库的 Tkinter 工具，用来从现有版本分支创建新的
Minecraft 版本适配分支：

1. 选择源分支目录
2. 选择新分支工作目录
3. 填写工程名和 gradle.properties 版本信息
4. 自动复制源码、构建脚本、wrapper，并运行 compileJava

如果编译失败，工具会解析 javac 的“Java文件:行号: 错误”信息，直接指出要改
哪个文件、哪一行、把什么改成什么；修正目标分支后可以直接点击“重新编译”，
不会重新覆盖已经修改过的代码。
"""

from __future__ import annotations

import os
import queue
import re
import shutil
import subprocess
import textwrap
import threading
from dataclasses import dataclass
from pathlib import Path
from tkinter import filedialog, messagebox, scrolledtext, ttk
import tkinter as tk

APP_TITLE = "Entity List HUD 版本移植向导"

COPY_ITEMS = [
    "src",
    "gradle",
    "build.gradle.kts",
    "settings.gradle.kts",
    "gradle.properties",
    "gradlew",
    "gradlew.bat",
    "LICENSE",
]

PROPERTY_FIELDS = [
    ("mod_version", "模组版本"),
    ("java_version", "Java 版本"),
    ("minecraft_version", "Minecraft 版本"),
    ("loader_version", "Fabric Loader"),
    ("fabric_api_version", "Fabric API"),
    ("loom_version", "Fabric Loom"),
    ("modmenu_version", "Mod Menu"),
]

REQUIRED_PROPERTIES = {
    "mod_version",
    "java_version",
    "minecraft_version",
    "loader_version",
    "fabric_api_version",
    "loom_version",
    "modmenu_version",
}

ERROR_HINTS = [
    (
        r"(visible.*protected|protected.*visible|visible.*受保护)",
        "按钮可见性 API 变化：旧代码直接访问了 protected 的 visible 字段，改用 setVisible(boolean) / isVisible()。",
    ),
    (
        r"(extractRenderState|extract render state)",
        "GUI/HUD 渲染接口签名变化：对比目标版本的 Screen、HudElement、GuiGraphicsExtractor，更新 extractRenderState 的参数和父类调用。",
    ),
    (
        r"(方法不会覆盖|does not override|不是抽象的.*未覆盖|not abstract.*override)",
        "父类或接口方法签名发生变化：在 IDEA 中 Ctrl+点击父类/接口，复制目标版本的新方法签名，再修改对应 override。",
    ),
    (
        r"(找不到符号|cannot find symbol)",
        "类、方法或字段可能被改名/移动/删除：用 Linkie 或 genSources 查看目标版本的实际名称，不要直接猜。",
    ),
    (
        r"(不兼容的类型|incompatible types)",
        "方法参数或返回类型变化：查看新方法的参数类型，使用新重载或正确控件，不要用强制转换绕过。",
    ),
    (
        r"(OptionInstance|addHeader|addBig|OptionsList)",
        "设置页控件 API 变化：检查目标版本的 OptionsList 是否支持 addHeader/addBig/对应参数类型，必要时补兼容 helper。",
    ),
    (
        r"(NumberFormatException|3-mojang|Could not setup Minecraft)",
        "Loom 与目标 Minecraft 版本不兼容：尝试调整 loom_version，并确认 Gradle wrapper 版本满足 Loom 要求。",
    ),
    (
        r"(Could not resolve|Could not find|Could not download)",
        "依赖版本不可用：检查 loader_version、fabric_api_version、loom_version、modmenu_version 是否与目标 Minecraft 匹配。",
    ),
    (
        r"(NoClassDefFoundError|ClassNotFoundException)",
        "运行时依赖缺失或版本不匹配：确认日志模块和 Fabric API/Mod Menu 属于目标版本，不要只加错版本的编译依赖。",
    ),
]

GENERIC_HINT = (
    "通用处理顺序：先处理第一条错误 → 查看目标版本对应类/接口 → 只修改目标分支 → "
    "重新编译。可以执行 ./gradlew genSources 生成反编译源码，并在 IDEA 中用 Ctrl+点击查看新签名。"
)


def read_properties(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith("#") or "=" not in stripped:
            continue
        key, value = stripped.split("=", 1)
        values[key.strip()] = value.strip()
    return values


def update_properties(text: str, values: dict[str, str]) -> str:
    lines = text.splitlines()
    seen: set[str] = set()
    output: list[str] = []
    for line in lines:
        stripped = line.strip()
        if stripped and not stripped.startswith("#") and "=" in stripped:
            key = stripped.split("=", 1)[0].strip()
            if key in values:
                output.append(f"{key}={values[key]}")
                seen.add(key)
                continue
        output.append(line)

    missing = [key for key in values if key not in seen]
    if missing:
        if output and output[-1].strip():
            output.append("")
        output.extend(f"{key}={values[key]}" for key in missing if values[key] != "")
    return "\n".join(output).rstrip() + "\n"


def update_settings_name(text: str, project_name: str) -> str:
    return re.sub(
        r'rootProject\.name\s*=\s*"[^"]*"',
        f'rootProject.name = "{project_name}"',
        text,
        count=1,
    )


def update_hardcoded_loom(text: str, loom_version: str) -> str:
    # 1.21.x 的 build.gradle.kts 有时把 Loom 版本硬编码在 plugins 块里。
    patterns = [
        r'(id\("fabric-loom"\)\s+version\s+")[^"]+(")',
        r'(id\("net\.fabricmc\.fabric-loom"\)\s+version\s+")[^"]+(")',
    ]
    for pattern in patterns:
        text = re.sub(pattern, lambda m: f"{m.group(1)}{loom_version}{m.group(2)}", text)
    return text


def is_relative_to(path: Path, parent: Path) -> bool:
    try:
        path.resolve().relative_to(parent.resolve())
        return True
    except ValueError:
        return False


def copy_branch(source: Path, target: Path) -> None:
    if not source.is_dir():
        raise ValueError("源分支目录不存在。")
    if not (source / "gradle.properties").is_file() or not (source / "src").is_dir():
        raise ValueError("源目录不是有效的 Entity List HUD 版本分支：找不到 gradle.properties 或 src。")

    if target.resolve() == source.resolve():
        raise ValueError("目标目录不能和源分支相同。")
    if is_relative_to(target, source):
        raise ValueError("目标目录不能位于源分支目录内部。")
    if target.exists() and target.is_file():
        raise ValueError("目标路径是一个文件，不是目录。")
    if target.exists() and any(target.iterdir()):
        raise ValueError("目标目录已存在且不为空，请换一个空目录或先手动清理。")

    target.mkdir(parents=True, exist_ok=True)
    for name in COPY_ITEMS:
        src_path = source / name
        dst_path = target / name
        if not src_path.exists():
            continue
        if src_path.is_dir():
            shutil.copytree(src_path, dst_path, dirs_exist_ok=True)
        else:
            shutil.copy2(src_path, dst_path)

    if os.name != "nt":
        wrapper = target / "gradlew"
        if wrapper.is_file():
            wrapper.chmod(wrapper.stat().st_mode | 0o111)


def configure_branch(target: Path, project_name: str, properties: dict[str, str]) -> None:
    props_path = target / "gradle.properties"
    if not props_path.is_file():
        raise ValueError("目标目录中找不到 gradle.properties。")
    props_text = props_path.read_text(encoding="utf-8")
    props_path.write_text(update_properties(props_text, properties), encoding="utf-8")

    settings_path = target / "settings.gradle.kts"
    if settings_path.is_file():
        settings_text = settings_path.read_text(encoding="utf-8")
        settings_path.write_text(update_settings_name(settings_text, project_name), encoding="utf-8")

    build_path = target / "build.gradle.kts"
    if build_path.is_file():
        build_text = build_path.read_text(encoding="utf-8")
        build_path.write_text(update_hardcoded_loom(build_text, properties.get("loom_version", "")), encoding="utf-8")


def compile_command(target: Path) -> list[str]:
    if os.name == "nt":
        wrapper = target / "gradlew.bat"
        return ["cmd", "/c", str(wrapper), "compileJava", "--console=plain"]
    return [str(target / "gradlew"), "compileJava", "--console=plain"]


JAVA_ERROR_RE = re.compile(
    r"^(?P<path>.+\.java):(?P<line>\d+):\s*(?:error|错误|錯誤)\s*[:：]\s*(?P<message>.+?)\s*$",
    re.IGNORECASE,
)

SCREEN_SIGNATURE_RE = re.compile(
    r"^(?P<indent>[ \t]*)(?P<prefix>(?:(?:public|protected|private|final|static)\s+)*)"
    r"void\s+extractRenderState\s*\(\s*GuiGraphicsExtractor\s+(?P<g>[A-Za-z_]\w*)\s*,"
    r"\s*int\s+(?P<mx>[A-Za-z_]\w*)\s*,\s*int\s+(?P<my>[A-Za-z_]\w*)\s*,"
    r"\s*float\s+(?P<delta>[A-Za-z_]\w*)\s*\)\s*(?P<brace>\{)?\s*$"
)

SCREEN_SUPER_RE = re.compile(
    r"^(?P<indent>[ \t]*)super\.extractRenderState\s*\(\s*(?P<g>[A-Za-z_]\w*)\s*,"
    r"\s*[^,]+,\s*[^,]+,\s*[^)]+\s*\)\s*;\s*$"
)

HUD_SIGNATURE_RE = re.compile(
    r"^(?P<indent>[ \t]*)(?P<prefix>(?:(?:public|protected|private|final|static)\s+)*)"
    r"void\s+extractRenderState\s*\(\s*GuiGraphicsExtractor\s+(?P<g>[A-Za-z_]\w*)\s*,"
    r"\s*DeltaTracker\s+(?P<delta>[A-Za-z_]\w*)\s*\)\s*(?P<brace>\{)?\s*$"
)

VISIBLE_ASSIGN_RE = re.compile(
    r"^(?P<indent>[ \t]*)(?P<prefix>.*?)"
    r"(?P<target>[A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*)\.visible\s*=\s*(?P<value>[^;]+);\s*$"
)

VISIBLE_READ_RE = re.compile(
    r"\b([A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*)\.visible\b(?!\s*\()"
)

ADD_HEADER_CALL_RE = re.compile(
    r"^(?P<indent>[ \t]*)(?:this\.)?list\.addHeader\s*\((?P<arg>.*)\);\s*$"
)

ADD_OPTIONS_RE = re.compile(
    r"^(?P<indent>[ \t]*)(?P<prefix>(?:(?:public|protected|private)\s+)*)void\s+addOptions\s*\(\s*\)\s*\{\s*$"
)


@dataclass
class CompileError:
    raw_path: str
    line: int
    message: str
    context: list[str]
    file_path: Path | None = None
    source_lines: list[str] | None = None
    display_path: str = ""

    @property
    def source_line(self) -> str:
        if self.source_lines and 1 <= self.line <= len(self.source_lines):
            return self.source_lines[self.line - 1].rstrip()
        return ""

    @property
    def full_text(self) -> str:
        return "\n".join([self.message, *self.context, self.source_line])


@dataclass
class EditSuggestion:
    line: int
    old: str
    new: str
    label: str = ""
    note: str = ""
    file_path: Path | None = None
    display_path: str = ""


def resolve_source_path(raw_path: str, target_root: Path | None) -> tuple[Path | None, str]:
    if target_root is None:
        return None, raw_path
    candidate = Path(raw_path)
    if candidate.is_file():
        resolved = candidate
    else:
        if not candidate.is_absolute():
            relative = target_root / candidate
            if relative.is_file():
                resolved = relative
            else:
                resolved = None
        else:
            resolved = None
        if resolved is None:
            name = Path(raw_path.replace("\\", "/")).name
            matches = list((target_root / "src").rglob(name)) if (target_root / "src").is_dir() else []
            resolved = matches[0] if len(matches) == 1 else None
    if resolved is None:
        return None, raw_path.replace("\\", "/")
    try:
        display = resolved.resolve().relative_to(target_root.resolve()).as_posix()
    except ValueError:
        display = resolved.as_posix()
    return resolved, display


def parse_compile_errors(lines: list[str], target_root: Path | None = None) -> list[CompileError]:
    errors: list[CompileError] = []
    seen: set[tuple[str, int, str]] = set()
    i = 0
    while i < len(lines):
        match = JAVA_ERROR_RE.match(lines[i].strip())
        if not match:
            i += 1
            continue

        raw_path = match.group("path")
        line_no = int(match.group("line"))
        message = match.group("message").strip()
        context: list[str] = []
        j = i + 1
        while j < len(lines) and len(context) < 6:
            stripped = lines[j].strip()
            if JAVA_ERROR_RE.match(stripped):
                break
            if opts_are_summary(stripped):
                break
            if stripped:
                context.append(lines[j].rstrip())
            elif context:
                break
            j += 1

        key = (raw_path, line_no, message)
        if key not in seen:
            seen.add(key)
            file_path, display = resolve_source_path(raw_path, target_root)
            source_lines: list[str] | None = None
            if file_path is not None:
                try:
                    source_lines = file_path.read_text(encoding="utf-8", errors="replace").splitlines()
                except OSError:
                    source_lines = None
            errors.append(
                CompileError(
                    raw_path=raw_path,
                    line=line_no,
                    message=message,
                    context=context,
                    file_path=file_path,
                    source_lines=source_lines,
                    display_path=display,
                )
            )
        i = j
    return errors


def opts_are_summary(stripped: str) -> bool:
    return bool(
        re.match(r"^\d+\s+(errors?|个错误|錯誤)", stripped, re.IGNORECASE)
        or stripped.startswith("> Task")
        or stripped.startswith("FAILURE:")
        or stripped.startswith("BUILD FAILED")
    )


def version_tuple(version: str) -> tuple[int, ...]:
    return tuple(int(part) for part in re.findall(r"\d+", version))


def version_at_least(version: str, minimum: tuple[int, ...]) -> bool:
    current = version_tuple(version)
    return bool(current) and current >= minimum


def rewrite_visible_line(line: str) -> str | None:
    raw = line.rstrip()
    assign = VISIBLE_ASSIGN_RE.match(raw)
    if assign:
        return (
            f"{assign.group('indent')}{assign.group('prefix')}{assign.group('target')}"
            f".setVisible({assign.group('value')});"
        )
    read = VISIBLE_READ_RE.sub(r"\1.isVisible()", raw)
    if read != raw:
        return read
    return None


def is_override_diagnostic(error: CompileError) -> bool:
    message = error.message.lower()
    return any(
        marker in message
        for marker in ("does not override", "不会覆盖", "无法覆盖", "無法覆寫")
    )


def plan_visible_edits(error: CompileError) -> list[EditSuggestion]:
    message = error.full_text.lower()
    if "visible" not in message:
        return []
    if "protected" not in message and "受保护" not in message:
        return []
    if not error.source_lines or not (1 <= error.line <= len(error.source_lines)):
        return []
    old = error.source_lines[error.line - 1].rstrip()
    new = rewrite_visible_line(old)
    if new is None or new == old:
        return []
    return [EditSuggestion(error.line, old, new, "字段改方法", "visible 字段访问改为 setVisible(...) 或 isVisible()")]


def plan_screen_edits(error: CompileError) -> list[EditSuggestion]:
    if not error.source_lines:
        return []
    source_text = "\n".join(error.source_lines)
    if not re.search(r"\bextends\s+Screen\b", source_text) and not any(
        SCREEN_SIGNATURE_RE.match(line.rstrip()) for line in error.source_lines
    ):
        return []

    signature_lines: set[int] = set()
    super_lines: set[int] = set()
    edits: list[EditSuggestion] = []
    for line_no, line in enumerate(error.source_lines, 1):
        raw = line.rstrip()
        match = SCREEN_SIGNATURE_RE.match(raw)
        if match:
            signature_lines.add(line_no)
            indent = match.group("indent")
            prefix = match.group("prefix")
            g = match.group("g")
            mx = match.group("mx")
            my = match.group("my")
            delta = match.group("delta")
            inside = [
                f"{indent}    int {mx} = {g}.mouseX();",
                f"{indent}    int {my} = {g}.mouseY();",
                f"{indent}    float {delta} = {g}.partialTicks();",
            ]
            signature = f"{indent}{prefix}void extractRenderState(GuiGraphicsExtractor {g})"
            if match.group("brace"):
                new = signature + " {\n" + "\n".join(inside)
                note = "Screen.extractRenderState 改为单参数；鼠标坐标和部分刻从 GuiGraphicsExtractor 获取。"
            else:
                new = signature
                note = "签名改为单参数；请在方法体开头加入：\n" + "\n".join(inside)
            edits.append(EditSuggestion(line_no, raw, new, "Screen.extractRenderState 签名", note))
            continue

        super_match = SCREEN_SUPER_RE.match(raw)
        if super_match:
            super_lines.add(line_no)
            edits.append(
                EditSuggestion(
                    line_no,
                    raw,
                    f"{super_match.group('indent')}super.extractRenderState({super_match.group('g')});",
                    "super 调用同步去掉鼠标参数",
                )
            )

    if not edits:
        return []
    # javac 有时把“方法不会覆盖”报在 @Override 行，而不是方法签名行。
    mentioned = "extractRenderState" in error.full_text
    nearby = any(abs(error.line - line_no) <= 1 for line_no in signature_lines | super_lines)
    if not mentioned and not (nearby and is_override_diagnostic(error)):
        return []
    return edits


def plan_hud_edits(error: CompileError) -> list[EditSuggestion]:
    if not error.source_lines:
        return []

    edits: list[EditSuggestion] = []
    signature_lines: set[int] = set()
    for line_no, line in enumerate(error.source_lines, 1):
        raw = line.rstrip()
        match = HUD_SIGNATURE_RE.match(raw)
        if not match:
            continue
        signature_lines.add(line_no)
        new = (
            f"{match.group('indent')}{match.group('prefix')}"
            f"void extractRenderState(GuiGraphicsExtractor {match.group('g')})"
        )
        if match.group("brace"):
            new += " {"
        note = ""
        delta = match.group("delta")
        other_uses = [
            idx
            for idx, candidate in enumerate(error.source_lines, 1)
            if idx not in signature_lines and re.search(r"\b" + re.escape(delta) + r"\b", candidate)
        ]
        if other_uses:
            note = f"方法体第 {other_uses[0]} 行仍在使用 {delta}，需要一并删除或替换。"
        edits.append(EditSuggestion(line_no, raw, new, "HudElement.extractRenderState 签名", note))

    if not edits:
        return []
    # javac 有时把错误报在 @Override 行。
    mentioned = "extractRenderState" in error.full_text
    nearby = abs(error.line - next(iter(signature_lines))) <= 1
    if not mentioned and not (nearby and is_override_diagnostic(error)):
        return []

    for line_no, line in enumerate(error.source_lines, 1):
        if not re.match(r"^\s*import\s+net\.minecraft\.client\.DeltaTracker;\s*$", line):
            continue
        other_refs = [
            idx
            for idx, candidate in enumerate(error.source_lines, 1)
            if idx != line_no
            and idx not in signature_lines
            and re.search(r"\bDeltaTracker\b", candidate)
        ]
        if not other_refs:
            edits.append(
                EditSuggestion(
                    line_no,
                    line.rstrip(),
                    "（删除这一行）",
                    "删除未使用的 import",
                    "去掉 net.minecraft.client.DeltaTracker 的 import。",
                )
            )
        break
    return edits


def plan_resource_edits(error: CompileError, target_mc_version: str) -> list[EditSuggestion]:
    if not target_mc_version or not version_at_least(target_mc_version, (1, 21, 11)):
        return []
    if "ResourceLocation" not in error.full_text:
        return []
    if not error.source_lines:
        return []
    edits: list[EditSuggestion] = []
    for line_no, line in enumerate(error.source_lines, 1):
        raw = line.rstrip()
        if not re.search(r"\bResourceLocation\b", raw):
            continue
        new = re.sub(r"\bResourceLocation\b", "Identifier", raw)
        edits.append(
            EditSuggestion(
                line_no,
                raw,
                new,
                "ResourceLocation → Identifier",
                "目标版本使用 net.minecraft.resources.Identifier。",
            )
        )
    return edits


def plan_add_header_edits(error: CompileError, target_mc_version: str) -> list[EditSuggestion]:
    if not target_mc_version:
        return []
    target = version_tuple(target_mc_version)
    if not target or target >= (1, 21, 11):
        return []
    if "addHeader" not in error.full_text or not error.source_lines:
        return []

    calls: list[EditSuggestion] = []
    for line_no, line in enumerate(error.source_lines, 1):
        raw = line.rstrip()
        match = ADD_HEADER_CALL_RE.match(raw)
        if not match:
            continue
        calls.append(
            EditSuggestion(
                line_no,
                raw,
                f"{match.group('indent')}addHeader({match.group('arg')});",
                "OptionsList.addHeader 兼容",
                "目标版本的 OptionsList 没有 addHeader(Component)，改为调用新增的兼容 helper。",
            )
        )
    if not calls:
        return []

    edits = list(calls)
    has_helper = any(re.search(r"\bvoid\s+addHeader\s*\(", line) for line in error.source_lines)
    if not has_helper:
        for line_no, line in enumerate(error.source_lines, 1):
            raw = line.rstrip()
            match = ADD_OPTIONS_RE.match(raw)
            if not match:
                continue
            insert_line = line_no
            if insert_line > 1 and error.source_lines[insert_line - 2].strip() == "@Override":
                insert_line -= 1
            old = error.source_lines[insert_line - 1].rstrip()
            indent = match.group("indent")
            helper = (
                f"{indent}private void addHeader(Component text) {{\n"
                f"{indent}    list.addSmall(new StringWidget(list.getRowWidth(), 9, text, this.font), null);\n"
                f"{indent}}}"
            )
            edits.insert(
                0,
                EditSuggestion(
                    insert_line,
                    old,
                    helper + "\n\n" + old,
                    "新增 1.21.x 兼容 helper",
                    "在 addOptions() 前加入 helper；确认文件已 import StringWidget 和 Component。",
                ),
            )
            break
    edits.sort(key=lambda item: item.line)
    return edits


def format_edit(edit: EditSuggestion) -> list[str]:
    lines = [f"  第 {edit.line} 行" + (f"  [{edit.label}]" if edit.label else "")]
    old_text = textwrap.dedent(edit.old).strip("\n")
    new_text = textwrap.dedent(edit.new).strip("\n")
    lines.append("    把：")
    for part in old_text.splitlines() or [""]:
        lines.append(f"      {part}")
    lines.append("    改成：")
    for part in new_text.splitlines() or [""]:
        lines.append(f"      {part}")
    if edit.note:
        note_parts = edit.note.splitlines()
        lines.append(f"    说明：{note_parts[0]}")
        for part in note_parts[1:]:
            lines.append(f"          {part}")
    return lines


def collect_diagnostics(
    lines: list[str],
    target_root: Path | None = None,
    target_mc_version: str = "",
) -> tuple[str, list[EditSuggestion]]:
    errors = parse_compile_errors(lines, target_root)
    if not errors:
        text = "\n".join(lines)
        hints = [message for pattern, message in ERROR_HINTS if re.search(pattern, text, re.IGNORECASE)]
        if not hints:
            hints.append(
                "没有从日志中解析到 “Java文件:行号: error/错误: 说明” 格式的编译错误。"
                "请查看日志中第一条 error/错误，确认 Gradle、Loom 和依赖版本是否正确。"
            )
        return "未能按 Java 文件定位错误。\n\n" + "\n\n".join(hints) + "\n\n" + GENERIC_HINT, []

    blocks = [f"已定位到 {len(errors)} 个 Java 编译错误。下面给出具体文件、行号和修改建议。"]
    seen_rules: set[tuple[str, str]] = set()
    seen_errors: set[tuple[str, int, str]] = set()
    collected: list[EditSuggestion] = []

    for index, error in enumerate(errors, 1):
        error_key = (error.display_path, error.line, error.message)
        if error_key in seen_errors:
            continue
        seen_errors.add(error_key)

        display = error.display_path or error.raw_path
        block = [f"【错误 {index}】{display}:{error.line}", f"报错：{error.message}"]
        if error.source_line:
            block.append("当前代码：")
            block.append(f"    {error.source_line.strip()}")
        elif error.context:
            block.append("日志中的代码：")
            block.append(f"    {error.context[0].strip()}")

        extra_context = [
            line.strip()
            for line in error.context
            if re.search(r"(symbol|location|required|found|符号|位置|需要|找到)", line, re.IGNORECASE)
        ]
        if extra_context:
            block.append("补充信息：" + "；".join(extra_context))

        edits: list[EditSuggestion] = []
        deduped_rule = False
        for rule_key, candidate in (
            ("visible", plan_visible_edits(error)),
            ("screen", plan_screen_edits(error)),
            ("hud", plan_hud_edits(error)),
            ("resource", plan_resource_edits(error, target_mc_version)),
            ("addheader", plan_add_header_edits(error, target_mc_version)),
        ):
            if not candidate:
                continue
            dedupe_key = (display, rule_key)
            if rule_key in {"screen", "hud", "resource", "addheader"} and dedupe_key in seen_rules:
                deduped_rule = True
                continue
            if rule_key in {"screen", "hud", "resource", "addheader"}:
                seen_rules.add(dedupe_key)
            for edit in candidate:
                edit.file_path = error.file_path
                edit.display_path = display
                edits.append(edit)
                collected.append(edit)

        if edits:
            block.append(f"修改（{len(edits)} 处）：")
            for edit in edits:
                block.extend(format_edit(edit))
        elif deduped_rule:
            block.append("修改建议：")
            block.append("  这条错误属于上面已经列出的同一组修改（同一个文件、同一类 API 变化）。")
            block.append("  按上面的“把……改成……”清单修改该文件即可，然后点击“重新编译”。")
        else:
            block.append("修改建议：")
            block.append(f"  打开 {display}，定位到第 {error.line} 行。")
            if error.source_line:
                block.append("  这是当前报错的行；工具暂未内置这条报错的固定替换规则。")
                block.append("  请对照目标版本中对应的类/接口修改这一行。")
            block.append("  可执行 gradlew genSources，并在 IDEA 中 Ctrl+点击查看目标版本的方法签名。")

        blocks.append("\n".join(block))

    return "\n\n".join(blocks), collected


def analyze_errors(lines: list[str], target_root: Path | None = None, target_mc_version: str = "") -> str:
    return collect_diagnostics(lines, target_root, target_mc_version)[0]


def apply_auto_fixes(edits: list[EditSuggestion], target_root: Path) -> tuple[int, list[str]]:
    if not edits:
        return 0, ["没有可自动修改的内容。"]

    target_resolved = target_root.resolve()
    by_file: dict[Path, list[EditSuggestion]] = {}
    errors: list[str] = []
    for edit in edits:
        if edit.file_path is None:
            errors.append(f"{edit.display_path or '未知文件'}: 无法在目标目录中定位源文件")
            continue
        resolved = edit.file_path.resolve()
        if not is_relative_to(resolved, target_resolved):
            errors.append(f"{edit.display_path or resolved}: 不在目标分支目录内，已跳过")
            continue
        if not resolved.is_file():
            errors.append(f"{edit.display_path or resolved}: 文件不存在")
            continue
        by_file.setdefault(resolved, []).append(edit)

    applied = 0
    for path, file_edits in by_file.items():
        display = file_edits[0].display_path or path.name
        unique: list[EditSuggestion] = []
        seen: set[tuple[int, str, str]] = set()
        for edit in file_edits:
            key = (edit.line, edit.old, edit.new)
            if key not in seen:
                seen.add(key)
                unique.append(edit)

        line_map: dict[int, EditSuggestion] = {}
        conflict = False
        for edit in unique:
            previous = line_map.get(edit.line)
            if previous is not None and (previous.old != edit.old or previous.new != edit.new):
                errors.append(f"{display}: 第 {edit.line} 行同时存在多条不同修改，已跳过整个文件")
                conflict = True
                break
            line_map[edit.line] = edit
        if conflict:
            continue

        try:
            raw = path.read_text(encoding="utf-8")
        except OSError as exc:
            errors.append(f"{display}: 读取失败：{exc}")
            continue

        newline = "\r\n" if "\r\n" in raw else "\n"
        had_trailing_newline = raw.endswith(("\n", "\r"))
        lines = raw.splitlines()

        mismatch = ""
        for edit in unique:
            if not (1 <= edit.line <= len(lines)):
                mismatch = f"第 {edit.line} 行超出文件范围"
                break
            if lines[edit.line - 1].rstrip() != edit.old.rstrip():
                mismatch = f"第 {edit.line} 行内容已经变化，不再匹配旧代码"
                break
        if mismatch:
            errors.append(f"{display}: {mismatch}，已跳过整个文件")
            continue

        for edit in sorted(unique, key=lambda item: item.line, reverse=True):
            index = edit.line - 1
            if edit.new.strip() == "（删除这一行）":
                del lines[index]
            else:
                lines[index:index + 1] = edit.new.split("\n")

        new_text = newline.join(lines)
        if had_trailing_newline:
            new_text += newline
        try:
            with open(path, "w", encoding="utf-8", newline="") as handle:
                handle.write(new_text)
        except OSError as exc:
            errors.append(f"{display}: 写入失败：{exc}")
            continue
        applied += len(unique)

    return applied, errors


class PortWizard(tk.Tk):
    def __init__(self) -> None:
        super().__init__()
        self.title(APP_TITLE)
        self.geometry("1000x840")
        self.minsize(900, 740)

        self.step = 0
        self.source_var = tk.StringVar()
        self.target_var = tk.StringVar()
        self.project_var = tk.StringVar()
        self.property_vars: dict[str, tk.StringVar] = {key: tk.StringVar() for key, _ in PROPERTY_FIELDS}
        self.gradle_java_home_var = tk.StringVar()
        self.copied_to_var = tk.StringVar()

        self.queue: queue.Queue[tuple[str, object]] = queue.Queue()
        self.worker: threading.Thread | None = None
        self.running = False
        self.target_path: Path | None = None
        self.copied_source: Path | None = None
        self.copied_target: Path | None = None
        self.configured_target: Path | None = None
        self.log_lines: list[str] = []
        self.loaded_source: str | None = None
        self.pending_edits: list[EditSuggestion] = []

        self._build_header()
        self.content = ttk.Frame(self, padding=(16, 8, 16, 8))
        self.content.pack(fill="both", expand=True)

        self._build_navigation()
        self._build_pages()
        self._show_step(0)

    def _build_header(self) -> None:
        header = ttk.Frame(self, padding=(18, 14, 18, 6))
        header.pack(fill="x")
        ttk.Label(header, text=APP_TITLE, font=("Segoe UI", 16, "bold")).pack(anchor="w")
        self.step_label = ttk.Label(header, text="", font=("Segoe UI", 10))
        self.step_label.pack(anchor="w", pady=(4, 0))

    def _build_navigation(self) -> None:
        nav = ttk.Frame(self, padding=(16, 8, 16, 14))
        nav.pack(fill="x", side="bottom")
        self.back_button = ttk.Button(nav, text="上一步", command=self._back)
        self.back_button.pack(side="left")
        self.close_button = ttk.Button(nav, text="关闭", command=self._on_close)
        self.close_button.pack(side="right")
        self.next_button = ttk.Button(nav, text="下一步", command=self._next)
        self.next_button.pack(side="right", padx=(0, 8))

    def _entry_row(self, parent: ttk.Frame, row: int, label: str, variable: tk.StringVar,
                   browse: str | None = None) -> ttk.Entry:
        ttk.Label(parent, text=label).grid(row=row, column=0, sticky="w", padx=(0, 10), pady=6)
        entry = ttk.Entry(parent, textvariable=variable, width=70)
        entry.grid(row=row, column=1, sticky="ew", pady=6)
        if browse:
            ttk.Button(parent, text="浏览...", command=browse).grid(row=row, column=2, sticky="w", padx=(8, 0), pady=6)
        parent.columnconfigure(1, weight=1)
        return entry

    def _build_pages(self) -> None:
        self.pages: list[ttk.Frame] = []

        page1 = ttk.Frame(self.content)
        ttk.Label(page1, text="第 1 步：选择源版本分支", font=("Segoe UI", 12, "bold")).pack(anchor="w", pady=(0, 8))
        ttk.Label(page1, text="选择现有的版本分支目录，例如 Entity-List-HUD\\26.3。").pack(anchor="w", pady=(0, 12))
        row = ttk.Frame(page1)
        row.pack(fill="x")
        self._entry_row(row, 0, "源分支目录", self.source_var, self._choose_source)
        ttk.Label(
            page1,
            text="工具会读取该目录的 gradle.properties、src、build.gradle.kts、settings.gradle.kts、gradle wrapper 和 LICENSE。",
            foreground="#555555",
            wraplength=820,
        ).pack(anchor="w", pady=(12, 0))
        self.pages.append(page1)

        page2 = ttk.Frame(self.content)
        ttk.Label(page2, text="第 2 步：选择新分支工作目录", font=("Segoe UI", 12, "bold")).pack(anchor="w", pady=(0, 8))
        ttk.Label(page2, text="例如 Entity-List-HUD\\26.5。点击下一步后会自动复制；目录不存在会自动创建，已存在且非空时不会覆盖。").pack(anchor="w", pady=(0, 12))
        row = ttk.Frame(page2)
        row.pack(fill="x")
        self._entry_row(row, 0, "新分支目录", self.target_var, self._choose_target)
        ttk.Label(
            page2,
            text="复制内容：src、gradle/、gradlew、gradlew.bat、build.gradle.kts、settings.gradle.kts、gradle.properties、LICENSE。不会复制 .gradle 和 build。",
            foreground="#555555",
            wraplength=820,
        ).pack(anchor="w", pady=(12, 0))
        self.pages.append(page2)

        page3 = ttk.Frame(self.content)
        ttk.Label(page3, text="第 3 步：工程名与版本参数", font=("Segoe UI", 12, "bold")).pack(anchor="w", pady=(0, 8))
        ttk.Label(page3, text="下面的值默认来自源分支；按目标 Minecraft 版本修改后点击下一步，工具会把它们写入目标分支。").pack(anchor="w", pady=(0, 6))
        ttk.Label(page3, textvariable=self.copied_to_var, foreground="#2E7D32").pack(anchor="w", pady=(0, 8))

        form = ttk.Frame(page3)
        form.pack(fill="x")
        row = 0
        self._entry_row(form, row, "工程名（settings.gradle.kts）", self.project_var)
        row += 1
        for key, label in PROPERTY_FIELDS:
            ttk.Label(form, text=f"{label}（{key}）").grid(row=row, column=0, sticky="w", padx=(0, 10), pady=5)
            ttk.Entry(form, textvariable=self.property_vars[key], width=70).grid(row=row, column=1, sticky="ew", pady=5)
            row += 1
        ttk.Label(form, text="Gradle Java Home（org.gradle.java.home，可留空）").grid(row=row, column=0, sticky="w", padx=(0, 10), pady=5)
        ttk.Entry(form, textvariable=self.gradle_java_home_var, width=70).grid(row=row, column=1, sticky="ew", pady=5)
        ttk.Label(
            page3,
            text="Loom 版本同时用于 settings.gradle.kts，以及 build.gradle.kts 中硬编码的 fabric-loom 插件版本。",
            foreground="#555555",
            wraplength=820,
        ).pack(anchor="w", pady=(10, 0))
        self.pages.append(page3)

        page4 = ttk.Frame(self.content)
        ttk.Label(page4, text="第 4 步：编译", font=("Segoe UI", 12, "bold")).pack(anchor="w", pady=(0, 8))
        self.summary = scrolledtext.ScrolledText(page4, height=6, wrap="word")
        self.summary.pack(fill="x", pady=(0, 8))
        self.summary.configure(state="disabled")

        controls = ttk.Frame(page4)
        controls.pack(fill="x", pady=(0, 8))
        self.compile_button = ttk.Button(controls, text="重新编译", command=self._start_compile, state="disabled")
        self.compile_button.pack(side="left")
        self.open_button = ttk.Button(controls, text="打开目标目录", command=self._open_target, state="disabled")
        self.open_button.pack(side="left", padx=(8, 0))
        self.copy_hints_button = ttk.Button(controls, text="复制修改清单", command=self._copy_hints)
        self.copy_hints_button.pack(side="left", padx=(8, 0))
        self.status_label = ttk.Label(controls, text="等待开始", foreground="#555555")
        self.status_label.pack(side="right")

        ttk.Label(page4, text="编译日志").pack(anchor="w")
        self.log = scrolledtext.ScrolledText(page4, height=9, wrap="none")
        self.log.pack(fill="both", expand=True, pady=(4, 8))
        self.log.configure(state="disabled")

        ttk.Label(page4, text="错误位置与修改清单（文件:行号，旧代码 → 新代码）").pack(anchor="w")
        self.hints = scrolledtext.ScrolledText(page4, height=10, wrap="word")
        self.hints.pack(fill="both", expand=False, pady=(4, 0))
        self.hints.configure(state="disabled")

        fix_bar = ttk.Frame(page4)
        fix_bar.pack(fill="x", pady=(8, 0))
        self.auto_fix_button = ttk.Button(
            fix_bar,
            text="一键自动修改（应用上方全部可自动修复项）",
            command=self._auto_fix,
            state="disabled",
        )
        self.auto_fix_button.pack(side="left")
        self.pages.append(page4)

    def _choose_source(self) -> None:
        path = filedialog.askdirectory(title="选择源版本分支目录", initialdir=self.source_var.get() or os.getcwd())
        if path:
            self.source_var.set(path)

    def _choose_target(self) -> None:
        path = filedialog.askdirectory(title="选择或定位新分支目录", initialdir=self.target_var.get() or os.getcwd())
        if path:
            self.target_var.set(path)

    def _show_step(self, step: int) -> None:
        self.step = step
        for i, page in enumerate(self.pages):
            if i == step:
                page.pack(fill="both", expand=True)
            else:
                page.pack_forget()
        titles = [
            "第 1 步 / 共 4 步：选择源分支",
            "第 2 步 / 共 4 步：选择目标目录",
            "第 3 步 / 共 4 步：填写工程名和 gradle.properties",
            "第 4 步 / 共 4 步：编译",
        ]
        self.step_label.configure(text=titles[step])
        self.back_button.configure(state="normal" if step > 0 and not self.running else "disabled")
        self.next_button.configure(state="normal" if step < 3 and not self.running else "disabled")
        if step == 2:
            self._load_defaults_if_needed()
            if self.copied_target is not None:
                self.copied_to_var.set(f"已复制到：{self.copied_target}")
        elif step == 3:
            self._load_defaults_if_needed()
            self._refresh_summary()

    def _load_defaults_if_needed(self) -> None:
        source_text = self.source_var.get().strip()
        if not source_text:
            return
        source = Path(source_text)
        key = str(source.resolve()) if source.exists() else source_text
        if key == self.loaded_source:
            return
        props_path = source / "gradle.properties"
        if not props_path.is_file():
            return
        props = read_properties(props_path)
        self.loaded_source = key
        self.project_var.set(f"EntityListHUD-{source.name}")
        for field, _ in PROPERTY_FIELDS:
            self.property_vars[field].set(props.get(field, ""))
        self.gradle_java_home_var.set(props.get("org.gradle.java.home", ""))

    def _validate_source(self) -> bool:
        source_text = self.source_var.get().strip()
        if not source_text:
            messagebox.showerror("缺少源分支", "请先选择源版本分支目录。")
            return False
        source = Path(source_text)
        if not source.is_dir() or not (source / "gradle.properties").is_file() or not (source / "src").is_dir():
            messagebox.showerror("源分支无效", "找不到 gradle.properties 或 src，请选择有效的版本分支目录。")
            return False
        return True

    def _validate_target(self) -> bool:
        target_text = self.target_var.get().strip()
        if not target_text:
            messagebox.showerror("缺少目标目录", "请填写新分支工作目录。")
            return False
        target = Path(target_text)
        if target.exists() and target.is_file():
            messagebox.showerror("目标无效", "目标路径是一个文件，不是目录。")
            return False
        source = Path(self.source_var.get().strip())
        target_resolved = target.resolve()
        source_resolved = source.resolve()
        if target_resolved == source_resolved or is_relative_to(target, source):
            messagebox.showerror("目标无效", "目标目录不能和源分支相同，也不能位于源分支内部。")
            return False
        if target.exists() and target.is_dir() and any(target.iterdir()):
            already_copied = (
                self.copied_target == target_resolved
                and self.copied_source == source_resolved
            )
            if not already_copied:
                messagebox.showerror("目标目录非空", "目标目录已存在且不为空，请换一个空目录或先手动清理。")
                return False
        return True

    def _validate_properties(self) -> dict[str, str] | None:
        project_name = self.project_var.get().strip()
        if not project_name or '"' in project_name or "\n" in project_name:
            messagebox.showerror("工程名无效", "工程名不能为空，也不能包含双引号或换行。")
            return None
        values: dict[str, str] = {}
        for key, _ in PROPERTY_FIELDS:
            value = self.property_vars[key].get().strip()
            if key in REQUIRED_PROPERTIES and not value:
                messagebox.showerror("参数缺失", f"请填写 {key}。")
                return None
            values[key] = value
        if not values["java_version"].isdigit():
            messagebox.showerror("Java 版本无效", "java_version 应该是数字，例如 21 或 25。")
            return None
        java_home = self.gradle_java_home_var.get().strip()
        if java_home:
            values["org.gradle.java.home"] = java_home
        return {"project_name": project_name, "properties": values}

    def _refresh_summary(self) -> None:
        lines = [
            f"源分支：{self.source_var.get().strip()}",
            f"目标分支：{self.target_var.get().strip()}",
            f"工程名：{self.project_var.get().strip()}",
            "",
            "gradle.properties：",
        ]
        for key, label in PROPERTY_FIELDS:
            lines.append(f"  {label} ({key}) = {self.property_vars[key].get().strip()}")
        lines.append(f"  Gradle Java Home = {self.gradle_java_home_var.get().strip() or '（保持源文件）'}")
        lines.append("")
        lines.append("复制内容：src、gradle/、gradlew、gradlew.bat、build.gradle.kts、settings.gradle.kts、gradle.properties、LICENSE")
        lines.append("编译命令：gradlew compileJava --console=plain")
        self._set_text(self.summary, "\n".join(lines))

    @staticmethod
    def _set_text(widget: scrolledtext.ScrolledText, text: str) -> None:
        widget.configure(state="normal")
        widget.delete("1.0", "end")
        widget.insert("1.0", text)
        widget.configure(state="disabled")

    def _append_log(self, line: str) -> None:
        self.log_lines.append(line)
        self.log.configure(state="normal")
        self.log.insert("end", line + "\n")
        self.log.see("end")
        self.log.configure(state="disabled")

    def _back(self) -> None:
        if self.running or self.step == 0:
            return
        if self.step == 3:
            self._refresh_summary()
        self._show_step(self.step - 1)

    def _next(self) -> None:
        if self.running:
            return
        if self.step == 0:
            if not self._validate_source():
                return
            self._show_step(1)
            return

        if self.step == 1:
            if not self._validate_target():
                return
            source = Path(self.source_var.get().strip()).resolve()
            target = Path(self.target_var.get().strip()).resolve()
            if not (self.copied_target == target and self.copied_source == source):
                self.configure(cursor="watch")
                self.update_idletasks()
                try:
                    copy_branch(source, target)
                except Exception as exc:
                    messagebox.showerror("复制失败", str(exc))
                    return
                finally:
                    self.configure(cursor="")
                self.copied_source = source
                self.copied_target = target
                self.target_path = target
                self.configured_target = None
                self.log_lines = []
            self.copied_to_var.set(f"已复制到：{target}")
            self._show_step(2)
            return

        if self.step == 2:
            validation = self._validate_properties()
            if validation is None:
                return
            if self.target_path is None or self.copied_target != self.target_path:
                messagebox.showerror("尚未复制", "请返回第 2 步选择目标目录并完成复制。")
                return
            try:
                configure_branch(self.target_path, validation["project_name"], validation["properties"])
            except Exception as exc:
                messagebox.showerror("写入配置失败", str(exc))
                return
            self.configured_target = self.target_path
            self.log_lines = []
            self._set_text(self.log, "")
            self._set_text(self.hints, "")
            self._refresh_summary()
            self._show_step(3)
            self.after(120, self._start_compile)

    def _set_running(self, running: bool) -> None:
        self.running = running
        ready = (
            self.target_path is not None
            and self.configured_target is not None
            and self.configured_target == self.target_path
        )
        self.compile_button.configure(state="disabled" if running or not ready else "normal")
        self.open_button.configure(state="normal" if self.target_path and self.target_path.exists() else "disabled")
        self.back_button.configure(state="disabled" if running else ("normal" if self.step > 0 else "disabled"))
        self.next_button.configure(state="disabled" if running else ("normal" if self.step < 3 else "disabled"))
        self.close_button.configure(state="normal")

    def _start_compile(self) -> None:
        if self.running or self.step != 3:
            return
        if self.target_path is None or self.configured_target != self.target_path:
            return
        target = self.target_path
        self.log_lines = []
        self.pending_edits = []
        self.auto_fix_button.configure(state="disabled")
        self._set_text(self.log, "")
        self._set_text(self.hints, "")
        self.status_label.configure(text="正在编译...", foreground="#555555")
        self._set_running(True)

        def worker() -> None:
            try:
                self.queue.put(("log", "> " + " ".join(compile_command(target))))
                code = self._run_compile(target)
                self.queue.put(("done", code))
            except Exception as exc:
                self.queue.put(("failed", str(exc)))

        self.worker = threading.Thread(target=worker, daemon=True)
        self.worker.start()
        self.after(100, self._poll_queue)

    def _run_compile(self, target: Path) -> int:
        kwargs: dict[str, object] = {}
        if os.name == "nt" and hasattr(subprocess, "CREATE_NO_WINDOW"):
            kwargs["creationflags"] = subprocess.CREATE_NO_WINDOW
        process = subprocess.Popen(
            compile_command(target),
            cwd=str(target),
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            encoding="utf-8",
            errors="replace",
            bufsize=1,
            **kwargs,
        )
        assert process.stdout is not None
        for line in process.stdout:
            self.queue.put(("log", line.rstrip("\r\n")))
        return process.wait()

    def _poll_queue(self) -> None:
        finished = False
        try:
            while True:
                kind, payload = self.queue.get_nowait()
                if kind == "log":
                    self._append_log(str(payload))
                elif kind == "status":
                    self.status_label.configure(text=str(payload), foreground="#555555")
                elif kind == "failed":
                    self._set_running(False)
                    self.pending_edits = []
                    self.auto_fix_button.configure(state="disabled")
                    self.status_label.configure(text="执行失败", foreground="#C62828")
                    self._append_log("ERROR: " + str(payload))
                    self._set_text(self.hints, str(payload))
                    messagebox.showerror("失败", str(payload))
                    finished = True
                elif kind == "done":
                    self._set_running(False)
                    code = int(payload)
                    if code == 0:
                        self.pending_edits = []
                        self.auto_fix_button.configure(state="disabled")
                        build_cmd = "gradlew.bat build" if os.name == "nt" else "./gradlew build"
                        self.status_label.configure(text="编译成功（compileJava）", foreground="#2E7D32")
                        self._set_text(self.hints, f"编译成功。\n\n可以继续运行完整构建：\n  {build_cmd}\n\n并在实际游戏中验证界面和功能。")
                        messagebox.showinfo("编译成功", f"编译成功：\n{self.target_path}")
                    else:
                        self.status_label.configure(text=f"编译失败（退出码 {code}）", foreground="#C62828")
                        mc_version = self.property_vars["minecraft_version"].get().strip()
                        report, edits = collect_diagnostics(self.log_lines, self.target_path, mc_version)
                        self.pending_edits = edits
                        if edits:
                            report += (
                                f"\n\n可自动修复：{len(edits)} 处。"
                                "点击下方“一键自动修改”即可写入目标分支。"
                            )
                            self.auto_fix_button.configure(state="normal")
                        else:
                            self.auto_fix_button.configure(state="disabled")
                        self._set_text(self.hints, report)
                        if edits:
                            messagebox.showwarning(
                                "编译失败",
                                "编译失败，请查看下方修改清单。\n可点击“一键自动修改”，然后点击“重新编译”。",
                            )
                        else:
                            messagebox.showwarning(
                                "编译失败",
                                "编译失败，请查看下方修改清单。\n修正目标分支后可点击“重新编译”。",
                            )
                    finished = True
        except queue.Empty:
            pass
        if not finished and self.running:
            self.after(100, self._poll_queue)

    def _copy_hints(self) -> None:
        text = self.hints.get("1.0", "end-1c").strip()
        if not text:
            return
        self.clipboard_clear()
        self.clipboard_append(text)
        self.status_label.configure(text="修改清单已复制", foreground="#2E7D32")

    def _auto_fix(self) -> None:
        if self.running:
            return
        if self.target_path is None or not self.target_path.is_dir():
            messagebox.showerror("无法修改", "目标分支目录不存在。")
            return
        if not self.pending_edits:
            messagebox.showinfo("没有可修改项", "当前没有可自动执行的修改。")
            return

        unique: list[EditSuggestion] = []
        seen: set[tuple[str, int, str, str]] = set()
        for edit in self.pending_edits:
            key = (str(edit.file_path), edit.line, edit.old, edit.new)
            if key not in seen:
                seen.add(key)
                unique.append(edit)

        files = sorted({edit.display_path or (str(edit.file_path) if edit.file_path else "未知文件") for edit in unique})
        shown = "\n".join(f"  - {item}" for item in files[:12])
        if len(files) > 12:
            shown += f"\n  ... 还有 {len(files) - 12} 个文件"
        confirmed = messagebox.askyesno(
            "确认一键自动修改",
            f"将自动修改 {len(unique)} 处，涉及 {len(files)} 个文件：\n{shown}\n\n"
            "只修改与原代码完全匹配的行；内容已变化或互相冲突的文件会跳过。\n是否继续？",
        )
        if not confirmed:
            return

        applied, errors = apply_auto_fixes(unique, self.target_path)
        if applied <= 0:
            self.status_label.configure(text="一键自动修改未执行", foreground="#C62828")
            messagebox.showwarning("未修改", "没有文件被修改：\n" + "\n".join(errors[:10]))
            return

        self.auto_fix_button.configure(state="disabled")
        self.pending_edits = []
        current = self.hints.get("1.0", "end-1c").rstrip()
        result = f"\n\n━━ 自动修改结果 ━━\n已自动修改 {applied} 处。请点击“重新编译”。"
        if errors:
            result += "\n未修改：" + "；".join(errors[:10])
        self._set_text(self.hints, current + result)
        if errors:
            self.status_label.configure(text=f"已修改 {applied} 处，部分文件跳过", foreground="#B26A00")
            messagebox.showwarning(
                "部分完成",
                f"已自动修改 {applied} 处，但有文件被跳过：\n" + "\n".join(errors[:10]),
            )
        else:
            self.status_label.configure(text=f"已自动修改 {applied} 处，请重新编译", foreground="#2E7D32")
            messagebox.showinfo("修改完成", f"已自动修改 {applied} 处。\n现在点击“重新编译”。")

    def _open_target(self) -> None:
        if self.target_path is None or not self.target_path.exists():
            return
        try:
            if os.name == "nt":
                os.startfile(str(self.target_path))
            elif sys_platform() == "darwin":
                subprocess.Popen(["open", str(self.target_path)])
            else:
                subprocess.Popen(["xdg-open", str(self.target_path)])
        except Exception as exc:
            messagebox.showerror("打开失败", str(exc))

    def _on_close(self) -> None:
        if self.running:
            messagebox.showwarning("仍在运行", "编译仍在运行，请等待完成后再关闭。")
            return
        self.destroy()


def sys_platform() -> str:
    import sys
    return sys.platform


def main() -> None:
    app = PortWizard()
    app.mainloop()


if __name__ == "__main__":
    main()
