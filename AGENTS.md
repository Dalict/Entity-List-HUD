# Entity List HUD — AI/协作者项目指南

> 给没有历史上下文的人或 AI 使用的项目速览。先读这份和 `README_CN.md`。
>
> 核心原则：**做最小、可验证的修改；不要把“风格不同”当成 bug，不要把创意分支的设计搬进稳定版。**
>

## 1. 项目是什么

- 客户端 Fabric 模组 **Entity List HUD**，在屏幕边缘显示已加载的玩家、掉落物、实体列表，并提供 `H` 键全屏列表、冻结模式、设置、颜色配置和实体/掉落物选择器。
- 稳定版当前基线：`1.3.7`。产物归档在 `dist/1.3.7/`，共 15 个 Minecraft 版本 jar。
- 设计定位是**轻量、原生控件、小改动**；稳定版 GUI 主要使用原版控件，这是有意选择，不是待重构的遗留问题。
- 本仓库只有一条 git 分支 `main`。所谓“版本分支”是仓库根目录下的独立工程目录，不是 git 分支：

| 目录 | Minecraft | 运行时/映射 |
|---|---|---|
| `1.21.1-1.21.5/` | 1.21.1–1.21.5（`-P` 切换构建） | Java 21，Mojang 映射 |
| `1.21.6-1.21.8/` | 1.21.6–1.21.8（`-P` 切换构建） | Java 21，Mojang 映射 |
| `1.21.9-1.21.10/` | 1.21.9–1.21.10（`-P` 切换构建） | Java 21，Mojang 映射 |
| `1.21.11/` | 1.21.11 | Java 21，Mojang 映射 |
| `26.1.2/` | 26.1.2 | Java 25，无 remap |
| `26.2/` | 26.2 | Java 25，无 remap |
| `26.3/` | 26.3 | Java 25，无 remap |
| `26.4/` | 26.4 | Java 25，无 remap |

- 同级目录 `../Entity-List-HUD-26.3-Creative` 是独立实验分支（`2.0.x-creative`，自绘 Fluent 风格 UI、图标、胶囊 HUD 等），**不属于稳定版 1.3.x**。除非任务明确要求，不要把它当作稳定版行为或代码来源。

## 2. 代码地图（每个版本目录结构相同）

每个分支约 17 个 Java 文件、4100 行左右：

- `EntityListMod.java`：客户端入口、按键 `H`、HUD/collector 注册、tick 计数。
- `data/EntityCollector.java`：通过实体加载/卸载事件维护实体与掉落物计数；掉落物按 `(Item, hoverName)` 分组，实体按类型计数，不读取自定义名称。
- `hud/EntityListHud.java`：HUD 布局、锚点、缩放、偏移、玩家行、类别颜色、行数限制、出现/退场动画、行位置缓存。
- `hud/Anchor.java`：6 个锚点（左/右 × 上/中/下）。
- `gui/FullListScreen.java`：`H` 全屏列表、搜索、折叠分组、滚动条、三种冻结模式（排序/画面/列表）及冻结状态。
- `gui/MainConfigScreen.java`：设置页；原版 `OptionsSubScreen`/控件（不是创意版自绘 UI）。
- `gui/ColorConfigScreen.java`、`gui/PickerScreen.java`、`EntityPickerScreen.java`、`DropPickerScreen.java`、`gui/Scrollbar.java`：颜色输入、双栏选择器、滚动条。
- `gui/ValidatedEditBox.java`：带校验提交语义的输入框。
- `config/EntityListConfig.java`：`config/entitylist.json`，默认字段、范围夹取、旧版迁移、保存与 `configVersion`。
- `util/DistanceFormat.java`、`HealthFormat.java`、`PlayerSpec.java`、`compat/ModMenuIntegration.java`。
- `src/main/resources/assets/entitylist/lang/`：27 个语言文件；`fabric.mod.json` 使用 Gradle `processResources` 展开。

## 3. 必须保持的契约与已知陷阱

修改前先确认没有破坏这些行为：

1. **实体收集**只在加载/卸载事件和 tick 中发生，绘制线程不遍历世界；`master=OFF` 时停止 collector rebuild 和 HUD/列表显示，但仍要正确处理切换世界，避免持有旧 `ClientLevel`。
2. **HUD** 在 `tickCache` 开启时每 tick 只构建一次布局；动画使用连续 `hidden` 0..1，可中途反向；退场行占位直到淡出结束；行数上限、幽灵行、玩家最后距离快照都要保持。
3. **位置**：左锚点为 `EDGE_PADDING + offsetX`，右锚点保留右边缘可见（1.3.5/1.3.6 已修极端偏移/超宽夹取）；底部锚点内容超高时的纵向夹取仍是已知旧行为，未要求时不要顺手改。
4. **配置**：`schemaVersion=2` 的迁移只能执行一次；`allEntities`/`allDrops` 与选择列表的组合语义不能改；颜色是 6 位 `RRGGBB`；偏移范围 `-4096..4096`，scale `0.5..2.0`。
5. **冻结**：排序冻结保存顺序；画面冻结保存快照；列表冻结保留快照但实时刷新玩家/数量；`keepFreeze` 控制离开后是否保留；切换世界重置；`cachedFreezeMode` 等缓存键要和配置版本/tick 匹配。
6. **输入**：左键编号按分支实际代码，不要跨版本照搬：`1.21.1`–`1.21.8` 的旧 `mouseClicked(..., int button)` 和 `1.21.9`–`1.21.11` 的新事件 API 都使用 `button == 0`；当前 `26.x` 代码使用 `button == 1`。新输入 API 使用 `MouseButtonEvent`/`KeyEvent`。所有自绘/半自绘界面都要防止点击穿透、焦点丢失和返回时误触。
7. **动态资源**：不要把 `ItemStack`、`DefaultPlayerSkin.getDefaultSkin()` 等需要绑定组件/资源的对象放进静态初始化；26.3 在标题界面（Mod Menu 打开配置时）物品组件尚未绑定，静态初始化会导致 `ExceptionInInitializerError`，并污染整个 JVM 类状态。懒加载并捕获失败。
8. **已修复问题不要重复报告**（除非当前代码真的回归）：
   - 1.3.5：右锚点超宽内容 x 夹取、FullList 冻结缓存键、`ValidatedEditBox` 原子校验。
   - 1.3.6：极端偏移下右锚点下界/边界、配置注释修正。
   - 1.3.7：搜索框焦点统一走 `Screen.clearFocus()`（点击空白保留焦点，仅点击功能控件清焦点）；搜索占位使用原版 `gui.recipebook.search_hint` 灰色斜体；选择页按钮改为左取消/右完成；1.21.1–26.1.2 颜色页按钮补齐整行宽度；掉落物选择器在标题界面不再构造 `ItemStack`，避免 26.x 组件未绑定崩溃。

## 4. 版本移植流程

仓库没有自动移植脚本，按以下手工流程操作：

1. 先确认目标 Minecraft 版本需要哪个现有目录作为源目录：API 最接近的优先；不要覆盖源分支，复制成新目录，不复制 `.gradle/`、`build/`。
2. 更新 `settings.gradle.kts` 的 `rootProject.name`、`gradle.properties` 的 `mod_version`/`java_version`/`minecraft_version`/`loader_version`/`fabric_api_version`/`loom_version`/`modmenu_version`。1.21.x 的 Loom 版本可能硬编码在 `build.gradle.kts`；26.x 在 `settings.gradle.kts` 读取 `loom_version`。
3. 范围分支通过 `-P` 切换目标版本，例如：
   ```bash
   cd 1.21.1-1.21.5
   ./gradlew build \
     -Pminecraft_version=1.21.2 \
     -Pfabric_api_version=0.106.1+1.21.2 \
     -Pmodmenu_version=12.0.1
   ```
   单版本目录直接构建。
4. 运行编译：
   ```bash
   cd <branch>
   ./gradlew compileJava --console=plain          # Linux/macOS/Git Bash
   cmd /c gradlew.bat compileJava --console=plain # Windows cmd
   ```
5. 按编译错误修改；需要查目标版本 API 时先 `./gradlew genSources`，以目标版本源码为准，不要猜方法名。
6. 编译通过后还要做：完整 `build`、检查 jar 文件名/`fabric.mod.json`/资源、更新版本归档、进游戏测试。**编译成功 ≠ 移植完成。**

已知 API 断点（实际以编译器为准）：

- `1.21.1-1.21.5`：旧输入、`PoseStack`、旧相机 API；`Screen.render` 重绘背景问题。
- `1.21.6-1.21.8`：`Matrix3x2fStack`、旧输入、相机 `position()`。
- `1.21.9-1.21.10`：`MouseButtonEvent`/`KeyEvent`、`ResourceLocation`、左键 0。
- `1.21.11`：`Identifier`、新输入、左键 0。
- `26.1.2`：`client.screen`/`setScreen`、旧选项列表差异。
- `26.2`：`Gui.screen()`/`setScreen()`。
- `26.3`：`Gui.screen()`、`InputConstants.Type.KEYBOARD`。
- `26.4`：`Screen.extractRenderState(GuiGraphicsExtractor)` 单参数；HUD `extractRenderState(GuiGraphicsExtractor)` 单参数；鼠标坐标/partialTicks 从 `g` 获取；`visible` 变为 `setVisible()/isVisible()`；`pack.mcmeta` 使用 `pack_format 104`（26.3 为 `min_format/max_format [97,1]`）。

移植时还应注意：

- 1.21.x 使用 Java 21 + Mojang 映射；26.x 使用 Java 25 + 无 remap，Fabric API 只引入实际使用的模块。1.21.x 的 `gradle.properties` 带有本机 `org.gradle.java.home`（例如 `C:/Program Files/Java/jdk-21`），换机器构建时要改成本机路径或删掉并设置 `JAVA_HOME`。
- 版本号、Fabric API、ModMenu、Loom、Gradle wrapper 必须互相匹配；不能只改 `minecraft_version`。
- 资源包格式 `pack.mcmeta` 不参与 `compileJava` 检查，26.x 升级时要单独核对：26.1.2=84、26.2=88、26.3=`[97,1]`、26.4=104。
- 需要迁移 `visible` 字段、`extractRenderState` 签名、`ResourceLocation`/`Identifier` 时，只在目标分支修改，不要改动已经能构建的旧分支。

## 5. 构建、归档与发布约定

- 每次移植/修改都递增对应 `mod_version`（或按任务指定版本）；正式版一个模组版本归档一个 `dist/<mod_version>/`，包含对应所有 MC 版本 jar 与 `SHA256SUMS.txt`。当前 `1.3.7` 为 15 个 jar。
- **更新日志面向普通玩家，GitHub Release 使用英文**：用直白的英文描述玩家能理解的症状和变化，不要写类名、方法名、API、分支目录、提交哈希或内部实现（例如写 “Fixed the search box that could not be selected again after clicking elsewhere”，不要写 `Screen.clearFocus()`）。技术细节留在代码或提交信息里。
- 发布前检查：
  - jar 文件名版本与 `mod_version` 一致；
  - `fabric.mod.json` 的 `version` 与 `minecraft` 依赖正确；
  - 语言文件、图标、Mod Menu 入口在 jar 内；
  - 目标版本没有崩溃日志。
- 至少进游戏验证：
  - `H` 打开全屏列表、滚动条拖动、分类折叠、搜索框输入、`H` 关闭；
  - 冻结排序、冻结画面、冻结列表；
  - 设置页滚动和按钮不重叠；
  - 颜色输入与重置颜色；
  - 实体/掉落物选择器搜索、勾选、全选/禁用；
  - Mod Menu 配置入口；
  - HUD 玩家/掉落物/实体显示、淡入淡出、玩家退场；
  - 六个锚点、窗口缩放与 GUI 缩放；
  - 中文、英文和文言文本；
  - 设置页返回全屏列表不误触。
- 未经用户明确授权，不要 commit / push / tag / 创建 Release；不要打印或提交任何 GitHub token；不要修改用户游戏实例。
- 本工作副本的本地 `main` 与远端 `main` 可能因为是经 GitHub API 发布而具有不同的 commit SHA，但最终文件树内容一致；不要只凭 SHA 不一致就执行 `reset --hard`、强制推送或重新合并，先比较文件树/工作区状态。

## 6. 给 AI 的工作纪律（减少误挑刺）

- 先判断问题属于：真实可复现 bug、已知未修遗留、设计选择、还是纯风格偏好。只有第一类才值得改。
- 不要提出“大重构/换 UI 库/合并版本分支/统一 Yarn 或 Mojang 名”等破坏当前轻量定位的建议。
- 不要因为“可以用更高级实现”就改稳定版；稳定版优先小 diff、可审查、可回滚。
- 报告问题时给出文件/行号、触发条件、实际行为与预期行为；没有实机验证就明确写“仅编译验证/需实机确认”，不要虚报已验证。
- 修改跨版本前先确认目标分支目录与 Java/Loom 属性；改完至少运行 `compileJava` 与 `build`，并在总结中列出构建命令、产物路径与未知风险。
