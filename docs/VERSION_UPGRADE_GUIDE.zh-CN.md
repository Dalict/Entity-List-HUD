# 新 Minecraft 版本适配与构建指南

这份文档用于以后 Minecraft 发布新版本时，判断应该修改现有分支，还是新建兼容分支，并完成构建、测试和发布。

核心原则只有两条：

1. **一个分支文件夹只负责一套实际可编译的版本范围。**
2. **每个 Minecraft 版本单独构建、单独出 jar，不做一个通吃所有版本的 jar。**

分支命名规则见根目录 [VERSION_BRANCHES.md](../VERSION_BRANCHES.md)。

---

## 1. 先判断：新版本属于哪种情况

### 情况 A：只是补丁版本，API 基本没变

例如 `1.21.11` 变成 `1.21.12`，或者 `26.3` 变成 `26.3.1`。

处理方式：

- 先复制最接近的现有分支进行测试。
- 如果能直接编译，通常只需要改版本号。
- 如果原分支只能支持一个版本，按范围规则重命名，例如：
  `1.21.11/` → `1.21.11-1.21.12/`
- 不要直接改原目录名后忘记更新文档和构建工具。

### 情况 B：API 有小范围变化

例如新增或删除了某个 GUI 方法、输入事件、渲染类型。

处理方式：

- 优先在现有分支里做少量兼容修改。
- 如果修改后仍能同时构建范围内的全部版本，就继续保留原范围。
- 如果新版本需要删掉旧版本才能编译，说明 API 已经断代，应拆新分支。

### 情况 C：API 大改

例如渲染从 `GuiGraphics` 改成 `GuiGraphicsExtractor`，输入从
`mouseClicked(double, double, int)` 改成 `MouseButtonEvent`。

处理方式：

- 新建独立兼容分支，不要强行塞进旧分支。
- 以最接近的新版本源码为基础复制，再逐项修复编译错误。
- 旧分支继续维护旧版本，不要为了新版本破坏旧版本。

---

## 2. 收集目标版本的依赖信息

至少确认下面这些版本：

| 项目 | 用途 | 查询位置 |
|---|---|---|
| Minecraft | 目标游戏版本 | Fabric Meta 游戏版本列表 |
| Fabric Loader | 启动器/加载器 API | Fabric Meta loader 列表 |
| Fabric API | HUD、生命周期、按键等 API | Fabric Maven 或 Modrinth |
| Mod Menu | 可选配置入口 | Modrinth 或 Terraformers Maven |
| Fabric Loom | Gradle 构建插件 | Fabric Maven |
| Java | 编译和运行版本 | Minecraft 版本要求 |
| Gradle | Loom 兼容的 Gradle 版本 | Loom 发布说明 |

常用地址：

```text
https://meta.fabricmc.net/v2/versions/game
https://meta.fabricmc.net/v2/versions/loader/<Minecraft版本>
https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml
https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml
https://maven.terraformersmc.com/releases/com/terraformersmc/modmenu/maven-metadata.xml
```

注意：

- Fabric API 的版本后缀必须对应目标 Minecraft 版本，例如 `+1.21.11`、`+26.4`。
- Mod Menu 只作为可选依赖，通常使用 `compileOnly` 或 `modCompileOnly`。
- Loom 和 Gradle 也有兼容关系；Loom 太新可能要求更高 Gradle，Loom 太旧可能无法解析新版本 Minecraft。

---

## 3. 复制一个最接近的分支

不要从零新建工程。先找 API 最接近的分支复制。

例如要支持 `1.21.12`：

```powershell
Copy-Item -Recurse 1.21.11 1.21.11-1.21.12
Remove-Item -Recurse -Force 1.21.11-1.21.12\.gradle
Remove-Item -Recurse -Force 1.21.11-1.21.12\build
```

如果新版本只有一个，目录就直接叫版本号：

```text
26.5/
```

如果可以覆盖多个版本，目录名写成范围：

```text
26.4-26.5/
```

复制后先改 `settings.gradle.kts` 的工程名：

```kotlin
rootProject.name = "EntityListHUD-1.21.11-1.21.12"
```

---

## 4. 修改 gradle.properties

### 1.21.x 分支示例

```properties
org.gradle.java.home=C:/Program Files/Java/jdk-21
org.gradle.jvmargs=-Xmx2G

mod_version=1.2.20
maven_group=com.dalict
archives_base_name=entity-list-hud
java_version=21

minecraft_version=1.21.12
loader_version=0.18.2
fabric_api_version=0.141.7+1.21.11
loom_version=1.14-SNAPSHOT
modmenu_version=17.1.0-beta.2
```

上面只是格式示例，Fabric API 和 Mod Menu 必须换成目标版本可用的实际版本。

### 26.x 分支示例

```properties
org.gradle.jvmargs=-Xmx2G

mod_version=1.2.20
maven_group=com.dalict
archives_base_name=entity-list-hud
java_version=25

minecraft_version=26.5
loader_version=0.20.1
fabric_api_version=0.170.0+26.5
loom_version=1.20.2
modmenu_version=22.0.0
```

`java_version` 要跟目标 Minecraft 要求一致。当前项目中：

- 1.21.x 使用 Java 21
- 26.x 使用 Java 25

---

## 5. 是否需要改 build.gradle.kts

大多数补丁升级不需要改构建脚本，只改 `gradle.properties`。

### 1.21.x 的映射方式

当前 1.21.x 分支使用 Mojang 官方映射：

```kotlin
minecraft("com.mojang:minecraft:$minecraftVersion")
mappings(loom.officialMojangMappings())
```

因此源码里的类名是 Mojang 名称，例如 `ResourceLocation`、`Identifier`、`MouseButtonEvent`。

Fabric API 使用完整依赖：

```kotlin
modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
modCompileOnly("com.terraformersmc:modmenu:$modmenuVersion")
```

### 26.x 的映射方式

26.x 运行时直接使用 Mojang 名称，不需要 remap，所以通常没有 `mappings(...)`：

```kotlin
minecraft("com.mojang:minecraft:$minecraftVersion")
implementation("net.fabricmc:fabric-loader:$loaderVersion")
```

Fabric API 只引入实际使用的模块：

```kotlin
implementation(fabricApi.module("fabric-rendering-v1", fapiVersion))
implementation(fabricApi.module("fabric-lifecycle-events-v1", fapiVersion))
implementation(fabricApi.module("fabric-key-mapping-api-v1", fapiVersion))
compileOnly("com.terraformersmc:modmenu:$modmenuVersion")
```

不要随意把 26.x 改成 Yarn，或把 1.21.x 改成无映射；这会同时影响 API 名称和运行时兼容。

---

## 6. 编译并修复 API 错误

先只编译 Java，不要一上来跑完整构建：

```bash
./gradlew compileJava
```

完整构建：

```bash
./gradlew build
```

看第一个错误开始修。不要按文件顺序乱改，优先处理：

1. 类名/包名不存在
2. 方法签名不匹配
3. 接口未实现
4. 访问权限变化
5. 渲染或输入参数变化

### 当前已知的 API 断点

| 分支 | 主要差异 | 常见修复 |
|---|---|---|
| `1.21.1-1.21.5` | `Screen.render` 内部会绘制背景；`PoseStack`；旧鼠标事件；`Camera.getPosition()`；`OptionsList` 没有 `addHeader` | 自定义界面先画真实背景，再画文字，最后跳过 `super.render` 的重复背景；分类标题用 `StringWidget` 兼容 |
| `1.21.6-1.21.8` | `Matrix3x2fStack`；`Camera.position()`；旧鼠标事件；没有 `KeyMapping.Category` | 使用 Pose 矩阵的新方法；按键分类继续使用字符串 |
| `1.21.9-1.21.10` | 新 `MouseButtonEvent`/`KeyEvent`；`ResourceLocation`；`KeyMapping.Category`；左键编号为 0 | 输入方法改为事件对象；所有左键判断使用 `button == 0` |
| `1.21.11` | `Identifier` 取代 `ResourceLocation`；新输入 API；左键为 0 | 按 1.21.11 的实际映射修类名和输入 |
| `26.1.2` | `Minecraft.screen`/`setScreen`；`InputConstants.Type.KEYSYM`；旧选项列表 | 使用 `client.screen`、`client.setScreen`，分类标题做兼容 |
| `26.2` | 回到 `Gui.screen()`/`Gui.setScreen()`；`KEYSYM` | 按 26.2 实际 API 修 |
| `26.3` | `Gui.screen()`；`InputConstants.Type.KEYBOARD`；较新的选项列表 | 作为 26.3 独立分支维护 |
| `26.4` | `Screen.extractRenderState(GuiGraphicsExtractor)`；鼠标坐标从 `g.mouseX()`/`g.mouseY()` 获取；`setVisible()`；HUD 接口签名变化 | 使用新的渲染提取接口，不再使用旧的 `render(...)` 重载 |

注意：这张表是**当前代码的已知差异**，不是未来版本预言。新版本必须以实际编译错误为准。

---

## 7. 构建范围分支

一个文件夹覆盖多个版本时，使用 `-P` 指定目标版本：

```bash
cd 1.21.1-1.21.5
./gradlew build \
  -Pminecraft_version=1.21.2 \
  -Pfabric_api_version=0.106.1+1.21.2 \
  -Pmodmenu_version=12.0.1
```

单版本分支直接构建：

```bash
cd 26.4
./gradlew build
```

正式版本可以覆盖 `mod_version`：

```bash
./gradlew build -Pmod_version=1.2.20
```

产物应类似：

```text
build/libs/entity-list-hud-1.2.20-fabric-26.4.jar
```

构建后必须检查：

- 文件名里的模组版本正确
- 文件名里的 Minecraft 版本正确
- `fabric.mod.json` 的 `version` 正确
- `fabric.mod.json` 的 `minecraft` 依赖是目标范围
- jar 内含 `assets/entitylist/lang` 和图标
- Mod Menu 入口存在

---

## 8. 新版本必须做的测试清单

至少进入游戏验证：

- H 键打开全屏列表
- 全屏列表滚动条可点击、可拖动
- 分类 `+` / `-` 可点击
- 搜索框可输入，H 键可关闭
- 冻结排序、冻结画面、冻结列表
- 设置页可滚动，按钮不重叠
- 颜色输入和重置颜色
- 实体/掉落物选择器可搜索、勾选、全选/禁用
- Mod Menu 配置入口
- HUD 的玩家、掉落物、实体显示
- HUD 淡入/淡出和玩家退场
- 左上/左中/左下/右上/右中/右下锚点
- 窗口缩放、GUI 缩放
- 中文、英文和文言文本
- 设置页返回全屏列表时不会误触按钮
- 目标版本没有崩溃日志

只在编译通过之后做一次实机测试，不能只凭编译成功发布。

---

## 9. 常见错误

### `NoClassDefFoundError: org/slf4j/LoggerFactory`

运行环境没有 SLF4J。不要只加 `implementation` 依赖，确认运行时是否真的存在；也可以改用 Minecraft 自带的 Log4j。

### `OptionsList.addHeader` 不存在

部分 1.21 版本没有这个方法。用 `StringWidget` 或兼容 helper 绘制标题，不要直接删除设置分组。

### `Identifier` / `ResourceLocation` 不存在

这是映射代差。先确认当前分支使用的是 Yarn、Mojang 官方映射还是无映射，再统一改类名，不要手动在两个名字之间来回混用。

### 文字在背景后面或发糊

检查 `Screen.render` 是否在 `super.render` 里重新绘制背景。1.21.1–1.21.5 需要在自定义绘制前手动画真实背景，并在 `super.render` 时跳过重复背景。

### 滚动条、分类标题点不动

先检查鼠标左键编号：

```java
if (click.button() == 0) // 1.21.9+ 的左键
```

不要照搬 26.x 的按钮编号。

### `GuiGraphicsExtractor` 不存在或 `extractRenderState` 签名不匹配

说明版本还在旧的 `GuiGraphics` 渲染代，或已经进入新的提取渲染代。按目标版本实际接口改，不要强行套用 26.4 写法。

### Loom 报 Gradle 版本不足

升级 wrapper 或降低 Loom 版本。两者必须匹配：

```properties
distributionUrl=.../gradle-9.8.1-bin.zip
loom_version=1.19.7
```

### Fabric API 出现重复 class

通常是 API 版本和 Minecraft 版本不匹配，或同时引入了完整 API 和模块 API。清理依赖后重新编译。

---

## 10. 归档和发布

建议统一放入：

```text
dist/<模组版本>/
```

例如：

```text
dist/1.2.20/entity-list-hud-1.2.20-fabric-1.21.11.jar
```

同时生成校验：

```bash
sha256sum *.jar > SHA256SUMS.txt
```

发布时：

- 一个 Release 可以包含多个 Minecraft 版本的 jar
- 不同版本使用不同文件名
- 不要覆盖不同内容的同名 jar
- 如果只是给已存在的 Release 追加资产，不要移动或重建 Tag
- 发布说明要写清楚包含哪些 Minecraft 版本

---

## 11. 最短操作流程

新版本发布后，按这个顺序做：

1. 查 Minecraft、Loader、Fabric API、ModMenu、Loom、Java 版本。
2. 判断是否只是补丁升级，还是 API 断代。
3. 复制最接近的分支，删掉 `.gradle` 和 `build`。
4. 按规则命名文件夹：单版本用版本号，多版本用 `起始-结束`。
5. 改 `settings.gradle.kts`、`gradle.properties`。
6. 运行 `./gradlew compileJava`。
7. 按实际报错修复类名、方法签名、输入和渲染差异。
8. 运行 `./gradlew build`。
9. 检查 jar 元数据、语言资源和 Mod Menu 入口。
10. 进游戏完成测试清单。
11. 归档到 `dist/<模组版本>/`，生成 SHA256。
12. 发布到 Release，写清楚支持的 Minecraft 版本。

不要把“编译成功”当成“功能已经验证”。这个项目已经出现过编译通过但鼠标无法点击、文字被背景覆盖的问题。
