# Entity List HUD 零基础构建教程

这份教程写给第一次构建 Minecraft 模组的人。

不需要会写 Java，不需要装 Gradle，不需要 IDE。只要按步骤做，能把这个项目构建成可以在游戏里使用的 jar。

> 教程以 Windows 10/11 + Minecraft 26.3 为例。  
> 文中版本号只是示例，实际以项目里的 `gradle.properties` 为准。

---

## 0. 最短流程

如果你只想尽快构建：

1. 安装 Java 25。
2. 解压项目文件夹。
3. 双击项目根目录的 `一键构建.bat`。
4. 在窗口里点“应用并构建”。
5. 到 `dist/<模组版本>/` 找 jar。
6. 把 jar 放进游戏实例的 `mods` 文件夹。
7. 启动游戏。

下面每一步都解释为什么。

---

## 1. 先认识几个词

- **JDK / Java**：构建工具运行需要的环境。这个项目当前需要 Java 25。
- **Gradle**：构建工具。项目自带 `gradlew.bat`，不用单独安装 Gradle。
- **Fabric Loader**：让 Fabric 模组能加载的启动器组件。
- **Fabric API**：很多 Fabric 模组共用的基础库，游戏里需要安装。
- **jar**：构建出来的模组文件，放进 `mods` 文件夹。
- **Loom**：Fabric 的 Gradle 插件，负责下载 Minecraft、映射和依赖。
- **构建**：把 `src` 里的代码编译、打包成 jar。

---

## 2. 安装 Java 25

### 2.1 下载

推荐 Eclipse Temurin 25：

- 打开 <https://adoptium.net/>
- 选择 **Temurin 25 (LTS)**，Windows x64，`.msi` 安装包
- 安装时勾选 **Set JAVA_HOME variable** 和 **Add to PATH**（如果有这些选项）

### 2.2 检查

打开“命令提示符”或 PowerShell，输入：

```bat
java -version
```

看到类似：

```text
openjdk version "25..."
```

就说明安装成功。

如果显示 Java 8、17、21，说明系统里还有旧 Java，需要让 PATH 指向 25，或者设置 `JAVA_HOME`。

### 2.3 设置 JAVA_HOME（可选）

如果 `java -version` 不是 25，可以临时设置：

**PowerShell：**

```powershell
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-25.0.x-hotspot"
$env:Path="$env:JAVA_HOME\bin;$env:Path"
java -version
```

**CMD：**

```bat
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25.0.x-hotspot
set PATH=%JAVA_HOME%\bin;%PATH%
java -version
```

路径按你实际安装的位置改。

---

## 3. 准备项目

把项目文件夹放到一个路径简单的位置，例如：

```text
D:\MinecraftMods\EntityListHUD
```

尽量避免特别长的中文路径。项目根目录应该能看到：

```text
build.gradle.kts
gradle.properties
gradlew.bat
src\
tools\
一键构建.bat
```

如果看不到 `gradlew.bat`，说明你进错文件夹了。

---

## 4. 最省事：一键构建

### 4.1 安装 Python（只有用 GUI 才需要）

`一键构建.bat` 会打开一个 Python 图形窗口。

- 打开 <https://www.python.org/downloads/>
- 安装 Python 3.10 或更新版本
- 安装时勾选 **Add python.exe to PATH**

检查：

```bat
python --version
```

如果不想装 Python，可以直接看第 5 节手动构建。手动构建只需要 Java。

### 4.2 双击一键构建

双击项目根目录的：

```text
一键构建.bat
```

会打开“Entity List HUD 版本管理器”。

窗口里一般不用改，默认会读取：

- 模组版本
- Minecraft
- Fabric Loader
- Fabric API
- Loom
- ModMenu（可选编译依赖）
- Java 版本

### 4.3 点“应用并构建”

第一次构建会下载 Gradle、Minecraft、Fabric API 等依赖，可能需要几分钟。

日志里最后看到：

```text
BUILD SUCCESSFUL
```

就是成功。

如果失败，看日志里第一个 `error:` 或 `FAILURE`，再到第 8 节对照。

### 4.4 找不到 Python 时

如果双击后提示找不到 Python：

- 安装 Python 后重试，或者
- 直接用手动构建（第 5 节）

---

## 5. 手动构建

不装 Python 也能构建。

### 5.1 打开终端

在项目文件夹的地址栏输入：

```text
cmd
```

按回车，会在这个目录打开命令提示符。

或者在文件夹空白处按住 Shift + 右键，选择“在此处打开 PowerShell 窗口”。

### 5.2 执行构建

**CMD：**

```bat
gradlew.bat build
```

**PowerShell：**

```powershell
.\gradlew.bat build
```

**Git Bash：**

```bash
./gradlew build
```

第一次会下载依赖。看到：

```text
BUILD SUCCESSFUL
```

就成功了。

### 5.3 如果构建很慢

第一次构建慢是正常的，因为要下载：

- Gradle
- Minecraft
- Fabric Loader
- Fabric API
- ModMenu（可选编译依赖）

下载过一次后会缓存在用户目录，之后会快很多。

---

## 6. 构建产物在哪

### 6.1 原始输出

```text
build\libs\
```

里面会有类似：

```text
entity-list-hud-b1.1.33-fabric-26.3.jar
```

这个就是可以安装的模组。

### 6.2 归档输出

一键构建会额外复制到：

```text
dist\<模组版本>\
```

例如：

```text
dist\b1.1.33\entity-list-hud-b1.1.33-fabric-26.3.jar
dist\b1.1.33\SHA256SUMS.txt
```

`SHA256SUMS.txt` 是校验文件，用来确认 jar 没损坏。

### 6.3 应该装哪个 jar

装主 jar：

```text
entity-list-hud-...-fabric-26.3.jar
```

不要装：

- `-sources.jar`：源码包，不是模组
- `-dev.jar`：开发包，不是给正常游戏用的

当前构建一般只产出主 jar。

---

## 7. 安装到游戏

### 7.1 确认游戏环境

你需要：

- Minecraft 26.3
- Fabric Loader（建议 0.19.5 或更新的兼容版本）
- Fabric API（26.3 对应版本，示例 `0.169.0+26.3`）
- 可选：ModMenu（提供 Config 入口和 Modrinth 更新检查）

### 7.2 找到正确的 mods 文件夹

这一步最容易错。

**官方启动器：**

```text
.minecraft\mods\
```

**PCL / HMCL 等启动器，如果开启了版本隔离：**

```text
.minecraft\versions\<实例名>\mods\
```

例如：

```text
D:\Minecraft\.minecraft\versions\DTMC-26.3-2.0\mods\
```

不要只放到 `.minecraft\mods`，如果实例是隔离的，游戏不会读那里。

PCL 里可以右键实例，选择“打开文件夹”，再进 `mods`。

### 7.3 放进去

把主 jar 复制到 `mods`。

如果游戏正在运行，先退出游戏再替换 jar，避免文件被占用。

### 7.4 启动

启动游戏，进入世界。

- HUD 默认在屏幕左侧中间。
- 按 `H` 打开完整列表。
- 按 `H` 后再点右上角“设置”可以改配置。
- HUD 开关热键默认未绑定，需要自己在按键设置里绑。

设置可通过 H 键打开；安装 ModMenu 时也会提供 Config 入口，并可通过 Modrinth 检查更新。

---

## 8. 常见错误

### 8.1 `java -version` 不是 25

症状：

```text
Unsupported class file major version
```

或者 Gradle 直接报 Java 版本错误。

处理：

- 安装 Java 25
- 设置 `JAVA_HOME` 指向 JDK 25
- 确认 `java -version` 输出 25

### 8.2 `gradlew.bat` 一闪而过

不要在资源管理器里直接双击 `gradlew.bat`。

用终端运行，才能看到错误：

```bat
gradlew.bat build
```

### 8.3 下载依赖失败

症状：

```text
Could not resolve ...
Connection timed out
```

处理：

- 确认网络能访问 Fabric Maven / Modrinth
- 如果使用代理，在版本管理器里填代理，例如 `127.0.0.1:7890`
- 或者先让系统代理生效，再重新构建

第一次构建必须联网。

### 8.4 `NumberFormatException: "3-mojang"`

这通常是把 Minecraft 改成了当前 Loom/代码不支持的版本，例如把 26.3 改成 26.4。

处理：

- 不要直接改 MC 版本就构建
- 在版本管理器里点“恢复启动版本”
- 或把 `gradle.properties` 恢复为：

```properties
minecraft_version=26.3
loader_version=0.19.5
fabric_api_version=0.169.0+26.3
java_version=25
loom_version=1.18.4
modmenu_version=21.0.2
```

然后重新构建。

Fabric API 有 26.4 的版本，不代表当前 Loom 和源码能构建 26.4。

### 8.5 `Could not find or load main class ...GradleWrapperMain`

通常是 `gradle\wrapper\gradle-wrapper.jar` 缺失。

处理：

- 重新解压完整项目
- 确认 `gradle\wrapper\` 下有 `gradle-wrapper.jar` 和 `gradle-wrapper.properties`

### 8.6 构建成功，但游戏里没有模组

依次检查：

1. 装的是不是主 jar，不是 `-sources` / `-dev`。
2. jar 是不是放进了当前实例的 `mods`，不是另一个版本。
3. 游戏是不是 26.3。
4. Fabric Loader 和 Fabric API 是否安装。
5. 游戏日志里有没有：

```text
EntityList loaded
```

日志位置：

```text
.minecraft\versions\<实例>\logs\latest.log
```

6. 如果游戏崩溃，看：

```text
.minecraft\versions\<实例>\crash-reports\
```

### 8.7 有 HUD 但没有列表

- 按 `H` 试试。
- 检查设置里的总开关和 HUD 开关。
- 检查玩家/掉落物/实体三个显示开关。
- 检查行数上限是不是 0。
- 按 F1 / F3 会隐藏 HUD，再按一次恢复。

### 8.8 配置改了又变回去

- 游戏内改完设置后要正常关闭设置页，配置才会保存。
- 游戏运行时手改 `config/entitylist.json`，可能被游戏覆盖。
- 想重置配置，可以退出游戏后删除：

```text
.minecraft\versions\<实例>\config\entitylist.json
```

下次启动会生成默认配置。

---

## 9. 构建其他 Minecraft 版本

### 9.1 一个 jar 不能跨所有版本

Fabric 模组不是“一个 jar 全版本通吃”。1.20.1、1.21.x、26.3 的 Minecraft API 不同，必须分别构建。

### 9.2 只改 `gradle.properties` 不够

当前源码是按 26.3 的 HUD/GUI/输入 API 写的。

把 `minecraft_version` 改成 1.20.1 或 26.4，只是改了依赖版本，代码里的 API 名字和事件签名仍然对不上，构建会失败。

### 9.3 正确做法

- 当前 26.3 目录保持不动，作为参考。
- 复制一份项目，或用 git 分支。
- 用 `tools/version_wizard.py` 生成对应版本的清单：

```bash
python tools/version_wizard.py --version 1.20.1 --write
```

- 按清单改 HUD、GUI、输入适配。
- 再用一键构建或 `gradlew build`。

### 9.4 版本管理器不要乱点

“获取最新适配版本”可能会填成比当前代码更新的 MC。  
窗口现在会在改 MC 时二次确认；“恢复启动版本”可以回到启动时的基线。

这不是工具故障，是在提醒你：新 MC 版本需要代码适配。

---

## 10. 备份与恢复

### 10.1 构建前备份

最稳的备份就是复制整个项目文件夹：

```text
entity-list-standalone
entity-list-standalone-backup
```

不要只备份 `src`，`gradle.properties`、`build.gradle.kts`、`settings.gradle.kts` 也很重要。

### 10.2 保留 dist

`dist` 里是历史构建产物。同名版本重新构建但内容不同时，工具会自动加时间戳，不会覆盖旧 jar。

### 10.3 恢复 26.3

如果改版本后构建失败：

- 打开版本管理器，点“恢复启动版本”，再“应用并构建”
- 或手动把 `gradle.properties` 的版本段恢复为第 8.4 节的内容

---

## 11. 命令速查

| 操作 | CMD | PowerShell | Git Bash |
|---|---|---|---|
| 进入项目 | `cd /d D:\路径` | `cd D:\路径` | `cd /d/路径` |
| 构建 | `gradlew.bat build` | `.\gradlew.bat build` | `./gradlew build` |
| 清理后构建 | `gradlew.bat clean build` | `.\gradlew.bat clean build` | `./gradlew clean build` |
| 离线构建 | `gradlew.bat build --offline` | `.\gradlew.bat build --offline` | `./gradlew build --offline` |

离线构建只有在依赖都下载过之后才有用。

---

## 12. 最后再走一遍最短流程

1. 安装 Java 25。
2. 解压项目。
3. 双击 `一键构建.bat`。
4. 点“应用并构建”。
5. 看到 `BUILD SUCCESSFUL`。
6. 到 `dist\<版本>\` 找 jar。
7. 复制到当前实例的 `mods`。
8. 启动 26.3 + Fabric Loader + Fabric API。
9. 进游戏按 `H`。

如果只想记一件事：

> **构建用 Java 25，装模组放对实例的 mods，换 MC 版本要改代码适配，不是一个 jar 通吃。**
