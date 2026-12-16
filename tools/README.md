# Entity List HUD 版本移植向导

`version_port_wizard.py` 是一个只用 Python 标准库和 Tkinter 的本地工具，用来从现有版本分支创建新的 Minecraft 版本分支。

## 启动

在项目根目录双击：

```text
启动版本移植向导.bat
```

或手动运行：

```bash
python tools/version_port_wizard.py
```

需要 Python 3，并且 Python 自带 Tkinter。

## 四步流程

1. **选择源版本分支**：例如 `Entity-List-HUD\26.3`。
2. **选择新分支工作目录并自动复制**：例如 `Entity-List-HUD\26.5`。目录不存在会自动创建；目标目录非空时拒绝覆盖。
   - 复制 `src/`、`gradle/`、`gradlew`、`gradlew.bat`、`build.gradle.kts`、`settings.gradle.kts`、`gradle.properties`、`LICENSE`
   - 不复制 `.gradle/` 和 `build/`
   - 源分支不会被修改
3. **填写工程名和 gradle.properties**：
   - 工程名，写入 `settings.gradle.kts` 的 `rootProject.name`
   - `mod_version`
   - `java_version`
   - `minecraft_version`
   - `loader_version`
   - `fabric_api_version`
   - `loom_version`
   - `modmenu_version`
   - `org.gradle.java.home`（可选）
   - 点击下一步后，这些值会写入目标分支；`loom_version` 还会同步更新 `build.gradle.kts` 中硬编码的 `fabric-loom` 插件版本
4. **编译**：
   - 进入本页后自动运行 `gradlew compileJava --console=plain`
   - 编译失败时解析 javac 报错，按 `文件:行号` 给出修改清单：
     - 指出要打开哪个 Java 文件、第几行
     - 显示该行当前代码（“把什么”）
     - 能识别的版本 API 变化直接给出替换后的代码（“改成什么”）
   - 已内置的自动替换规则包括：
     - `visible` 受保护 → `setVisible(...)` / `isVisible()`
     - `Screen.extractRenderState` 签名变化，同时修正 `super.extractRenderState(...)` 调用
     - `HudElement.extractRenderState` 去掉 `DeltaTracker` 参数并删除无用 import
     - 目标为 1.21.11+ 时的 `ResourceLocation` → `Identifier`
     - 目标为 1.21.1–1.21.10 时给 `OptionsList` 补 `addHeader(Component)` 兼容 helper
   - 其他 javac 报错会精确指出文件、行号和当前代码，并提示对照目标版本 API 修改
   - 可点击“复制修改清单”把整份建议复制到剪贴板
   - 修改清单下方提供“一键自动修改”按钮，确认后自动把可识别修改写入目标分支
   - 自动修改前会逐行校验原代码；内容已变化、行号越界或同一行出现冲突修改时，会跳过整个文件并提示，不会强行硬改
   - 自动修改完成后点击“重新编译”即可，不需要打开编辑器手动修改
   - 编译成功后仍可手动执行 `gradlew build` 生成完整 jar

## 注意

- 工具只修改目标分支，不会改动源分支。
- 工具不会自动提交或推送 Git。
- 编译日志和错误建议只用于定位方向，最终仍应以目标 Minecraft 版本的实际 API 为准。
