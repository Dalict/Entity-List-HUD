# Entity List HUD — AI/协作者项目指南

> 给没有历史上下文的人或 AI 使用的项目速览。先读这份和 `README_CN.md`。
>
> 核心原则：**做最小、可验证的修改；不要把“风格不同”当成 bug，不要把创意分支的设计搬进稳定版。**

## 1. 项目是什么

- 客户端 Fabric 模组 **Entity List HUD**，在屏幕边缘显示已加载的玩家、掉落物、实体列表，并提供 `H` 键全屏列表、冻结模式、设置、颜色配置、位置/大小拖动和实体/掉落物选择器。
- 正式版本号：`1.3.9`。正式版一个模组版本归档一个 `dist/<mod_version>/`，包含下面全部 8 个 Minecraft 版本 jar 与 `SHA256SUMS.txt`。
- 设计定位是**轻量、原生控件、小改动**；GUI 主要使用原版 `Button`、`EditBox`、`ContainerObjectSelectionList` 和 `HeaderAndFooterLayout`，这是有意选择，不是待重构的遗留问题。
- 本仓库只有一条 git 分支 `main`。所谓“版本分支”是仓库根目录下的独立工程目录，不是 git 分支。
- **1.3.9+ 只支持以下 8 个 Minecraft 版本**：
  `1.21.1`、`1.21.4`、`1.21.8`、`1.21.11`、`26.2`、`26.3`、`26.4`、`26.4.1`。
  其他版本不再提供源码目录或构建产物，也不要主动恢复。

| 目录 | Minecraft | 默认目标 | 运行时/映射 |
|---|---|---|---|
| `1.21.1-1.21.4/` | 1.21.1、1.21.4 | 1.21.4 | Java 21，Mojang 映射 |
| `1.21.8/` | 1.21.8 | 1.21.8 | Java 21，Mojang 映射 |
| `1.21.11/` | 1.21.11 | 1.21.11 | Java 21，Mojang 映射 |
| `26.2/` | 26.2 | 26.2 | Java 25，无 remap |
| `26.3/` | 26.3 | 26.3 | Java 25，无 remap |
| `26.4-26.4.1/` | 26.4、26.4.1 | 26.4 | Java 25，无 remap |

范围目录切换目标时用 `-P`：

```bash
# 1.21.1
./gradlew build -Pminecraft_version=1.21.1 \
  -Pfabric_api_version=0.116.19+1.21.1 -Pmodmenu_version=11.0.5

# 1.21.4（默认，无需 -P）
./gradlew build

# 26.4.1
./gradlew build -Pminecraft_version=26.4.1 \
  -Pfabric_api_version=0.170.1+26.4.1 -Pmodmenu_version=22.0.0-rc.3
```

## 2. 代码地图（每个目录结构相同）

- `EntityListMod.java`：客户端入口、按键 `H` 与 HUD 切换键、HUD/collector 注册、tick 计数、配置延迟保存。
- `data/EntityCollector.java`：通过实体加载/卸载事件维护实体与掉落物计数；掉落物按 `(Item, hoverName)` 分组，实体按类型计数，不读取自定义名称。
- `hud/EntityListHud.java`：HUD 布局、锚点、缩放、偏移、玩家行、类别颜色、行数限制、出现/退场动画、行位置缓存。
- `hud/Anchor.java`：6 个锚点（左/右 × 上/中/下）。
- `config/EntityListConfig.java`：`config/entitylist.json`，默认字段、范围夹取、旧版迁移、保存与 `configVersion`。
- `gui/MainConfigScreen.java`：主设置页，使用 `Screen` + `HeaderAndFooterLayout` + `SettingsList`，与 Ok Zoomer 风格一致。
- `gui/SettingsList.java`：设置页列表包装，310px 列宽、150px 双列或 310px 单列、左对齐分组标题。
- `gui/ColorConfigScreen.java`：颜色页，全部输入框/按钮 310px 居中。
- `gui/PositionDragScreen.java`：位置与大小拖动页；预览块使用固定示例（1 个玩家 + 4 个分类），不受开关/过滤/行数上限影响，只按当前 `playerZone`、`sort`、锚点行展示位置排序/对齐，支持 0.5x/0.75x/1.0x/1.25x/1.5x/2.0x 预设，底部按钮为大小/完成。
- `gui/FullListScreen.java`：`H` 全屏多栏列表；每个分类是独立的原生 `ContainerObjectSelectionList`，栏内顶部为居中加粗下划线标题，超宽行文本在栏内横向滚动而不是省略号截断；三种冻结模式（排序/画面/列表）及冻结状态。
- `gui/PickerScreen.java`：双栏过滤选择器；参考 Language Reload/资源包布局，标题和搜索框在页眉，两栏各自原生列表/滚动条，行悬停高亮，组折叠和整组开关。
- `gui/EntityPickerScreen.java`、`gui/DropPickerScreen.java`：实体/掉落物选择器数据源。
- `gui/ValidatedEditBox.java`：带校验提交语义的输入框。
- `util/DistanceFormat.java`、`HealthFormat.java`、`PlayerSpec.java`、`compat/ModMenuIntegration.java`。
- `src/main/resources/assets/entitylist/lang/`：27 个语言文件，每个 128 个键，键集合必须完全一致；`fabric.mod.json` 使用 Gradle `processResources` 展开。

已删除且不要恢复：`Scrollbar.java`、`PositionConfigScreen.java`、数量格式设置 `countStyle`、括号颜色 `bracketColor`、聊天/背包显示开关 `showInChat`/`showInInventory`、主设置缩放滑块。

## 3. 必须保持的契约与已知陷阱

1. **实体收集**只在加载/卸载事件和 tick 中发生，绘制线程不遍历世界；`master=OFF` 时停止 collector rebuild 和 HUD/列表显示，但仍要正确处理切换世界，避免持有旧 `ClientLevel`。
2. **HUD** 在 `tickCache` 开启时每 tick 只构建一次布局；动画使用连续 `hidden` 0..1，可中途反向；退场行占位直到淡出结束；行数上限、幽灵行、玩家最后距离快照都要保持。
3. **位置与边距**：锚点公式仍是左 `EDGE_PADDING + offsetX` / 右 `screenWidth - EDGE_PADDING - blockWidth + offsetX`；正常大小内容必须保留至少 `EDGE_PADDING = 2` 屏幕边距，贴边偏移为 `0`，不能再出现 `-2`/`+2` 把文本推到物理边缘；极端超宽内容保留可见性回退。拖动页按贴边/居中的相对偏移换算，不依赖预览块绝对尺寸。
4. **拖动排序预览**：`playerZone=AUTO` 且锚点行为 `BOTTOM` 时玩家行在底部；`sort=AUTO` 时最长行在顶部（锚点非底部）或底部（锚点底部）；右锚点文本右对齐。
5. **配置**：`schemaVersion=2` 的迁移只能执行一次；`allEntities`/`allDrops` 与选择列表的组合语义不能改；颜色是 6 位 `RRGGBB`；偏移范围 `-4096..4096`，scale `0.5..2.0`；加载时会把无效 `anchor` 规范化回默认锚点。已删除字段旧配置中存在时会被 Gson 忽略，下次保存自动清理。
6. **数量格式**：固定为 ` xN`，不再有 `[xN]` 和括号颜色设置。
7. **屏幕显示**：HUD 在聊天栏显示，在背包/容器和其他界面隐藏；这两个开关已移除，不要恢复。
8. **冻结**：排序冻结保存顺序；画面冻结保存快照；列表冻结保留快照但实时刷新玩家/数量；`keepFreeze` 控制离开后是否保留；切换世界重置；`cachedFreezeMode` 等缓存键要和配置版本/tick 匹配。
9. **输入与渲染 API 断点**：
   - 左键编号：`1.21.1`、`1.21.4`、`1.21.8`、`1.21.11`、`26.2` 使用 `0`；`26.3`、`26.4`、`26.4.1` 使用 `1`（SDL）。
   - `1.21.1` / `1.21.4` / `1.21.8`：`GuiGraphics`、`render`、`drawString`、旧 `mouseClicked(double,double,int)`、旧 `Entry.render(...)`；旧版列表只支持固定 `itemHeight`，不支持可变行高，因此 `1.21.1-1.21.4` 与 `1.21.8` 的列表标题/分组行使用固定行高适配，间距与 26.x 略有差异。
   - `1.21.1–1.21.4`：`1.21.1` 没有 `Screen.getFont()`、`scrollAmount()`，`replaceEntries` 为 protected，滚动条方法名也不同；该分支用 `Minecraft.getInstance().font`、列表子类包装方法和按方法签名查找的反射滚动辅助兼容 `1.21.1` 与 `1.21.4`（不要按字符串方法名反射），选择器标题也通过签名/字段类型兼容列表头部。`1.21.1–1.21.4` 使用 `PoseStack.pushPose/popPose` 和手动背景跳过逻辑。
   - `1.21.8`：`Matrix3x2fStack`，旧列表/输入 API，`Screen.render` 不再自动画背景。
   - `1.21.11`：`GuiGraphics`、`renderContent`、`MouseButtonEvent`（左键 0）、`ResourceLocation`/`Identifier` 以该分支代码为准。
   - `26.2`：`GuiGraphicsExtractor` 四参数 `extractRenderState`、`minecraft.gui.setScreen`、左键 0。
   - `26.3`：`GuiGraphicsExtractor` 四参数、SDL 左键 1。
   - `26.4` / `26.4.1`：单参数 `extractRenderState(GuiGraphicsExtractor)` 和 `extractContent(GuiGraphicsExtractor, boolean)`；鼠标/partialTicks 从 `g.mouseX()/mouseY()/partialTicks()` 取；`visible` 改为 `setVisible()/isVisible()`；`pack.mcmeta` 使用 `pack_format 104`；左键 1。
10. **列表与焦点**：
    - `SettingsList`、`HudList`、`PickerList` 都是原版 `ContainerObjectSelectionList` 子类；搜索框焦点在 H/选择器里有专门的恢复逻辑（点击行文本保留搜索焦点，点击按钮/滚动条正常转移焦点），不要删。
    - 选择器顶部标题是不可选中的列表内容行（`ContainerObjectSelectionList.entriesCanBeSelected=false`），这是有意行为；不要为了模仿资源包界面的选中副作用而改成可选中。
    - 26.x 选择器按钮是懒创建（条目首次渲染时创建），避免掉落物选择器一次分配上千个 `Button`；旧分支条目固定高度适配也是有意兼容层。
11. **动态资源**：不要把 `ItemStack`、`DefaultPlayerSkin.getDefaultSkin()` 等需要绑定组件/资源的对象放进静态初始化；26.x 在标题界面（Mod Menu 打开配置时）物品组件尚未绑定，静态初始化会导致 `ExceptionInInitializerError`，并污染整个 JVM 类状态。懒加载并捕获失败。

## 4. 版本移植/维护流程

1. 只在已支持的 6 个源码目录中维护；不要为未列出 MC 版本新增目录或构建目标。
2. 范围目录通过 `-P` 切换目标版本（1.21.1 / 1.21.4、26.4 / 26.4.1）；单版本目录直接构建。
3. 改完每个受影响目标后至少运行对应 `./gradlew build --console=plain`；26.4.1 必须用上面的 `-P` 参数验证，不要只看默认 26.4。
4. 编译通过后检查 `fabric.mod.json` 的 `version`、`minecraft` 依赖、27 个语言文件键集合、Mod Menu 入口、资源文件。
5. 需要查版本 API 时先 `./gradlew genSources`，以目标版本源码为准，不要猜方法名。
6. **编译成功 ≠ 移植完成**；需要进游戏验证见第 5 节。

## 5. 构建、归档与发布约定

- 正式版归档一个模组版本一个 `dist/<mod_version>/`，`1.3.9` 应包含上述 8 个 Minecraft 版本 jar：
  `1.21.1`、`1.21.4`、`1.21.8`、`1.21.11`、`26.2`、`26.3`、`26.4`、`26.4.1`，以及 `SHA256SUMS.txt`。
- **更新日志面向普通玩家，GitHub Release 使用英文**：用直白的英文描述玩家能理解的症状和变化，不要写类名、方法名、API、分支目录、提交哈希或内部实现。
- 发布前检查：
  - jar 文件名版本与 `mod_version` 一致；
  - `fabric.mod.json` 的 `version` 与 `minecraft` 依赖正确；
  - 27 个语言文件键一致，图标、Mod Menu 入口在 jar 内；
  - 目标版本没有崩溃日志。
- 至少进游戏验证：
  - `H` 打开多栏全屏列表、各栏滚动条、搜索框输入、`H` 关闭；
  - 冻结排序、冻结画面、冻结列表；
  - 设置页滚动、左对齐标题、重置、返回不误触；
  - 颜色输入与重置颜色；
  - 位置与大小拖动：贴边保留 2px 边距、大小预设循环、预览排序、完成返回；
  - 实体/掉落物选择器：搜索、折叠、整组开关、单条启用/移除、取消/完成、滚动条；
  - Mod Menu 配置入口；
  - HUD 五类显示、淡入淡出、玩家退场、聊天栏显示/背包隐藏；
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
- 修改跨版本前先确认目标分支目录与 Java/Loom 属性；改完至少运行目标版本 `compileJava` 与 `build`，并在总结中列出构建命令、产物路径与未知风险。
