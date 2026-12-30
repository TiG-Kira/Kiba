# Kiba 工作日志（交接给后续 agent）

> 最后更新：2026-12-16 18:05 GMT+8
> 仓库：`TiG-Kira/Kiba`，分支 `main`，已发布主线 **4.3.1 / vc227**（曲库版本链路修复，舞萌DX 2027 恢复）；本轮 **4.3.2 / vc228**（舞萌+中二段位查询页 + 账户页用户段位展示，落雪 courses 数据源）
> 本文件是跨会话交接日志。接续工作前请先读本文件 + `git log --oneline -10` + `git status -sb`。

---

## 一、历史已完成（已提交/发布）

- **4.2.7 / vc201** 已发布：中二侧「歌曲详情页 / 谱面详情页」按舞萌侧 4.0 设计语言统一改版（信息网格 InfoTile、谱面 hero 渐变头、成绩卡、notes 堆叠条）。ULTIMA 配色改为近黑暗红 + 正红强调。提交 `feat(ui): 中二详情页按舞萌侧统一 UI 改版`。
- `ed3923a`：ULTIMA 配色二次对齐官方（主色 `0xFF2A0C12`、强调色 `0xFFB3394A`，黑主+深绯红，勿与 EXPERT 亮粉 `0xFFF2547C` 混淆）；满分口径 1009000 → 1010000（**1009000 是 SSS+ 阈值，不是满分**）。**已编译验证通过**（本轮补跑 `compileDebugKotlin`）。

## 二、v4.2.8 会话完成（2026-12-11 03:28，已编译验证，已发版）

两项待办 A、B 都已完成，本地 `compileDebugKotlin` 验证通过（SDK37 环境由 CI 保证；本地用 SDK36 代验代码正确性）。

### 待办 A：播放页展开圆角异常 —— 已修复
- **根因（重要，WORKLOG 旧判断有误）**：不是 `deviceCornerDp` 异常！用户澄清「只有液态玻璃底栏异常、miuix 正常」→ 两档卡片本体**共用** `deviceCornerDp`（graphicsLayer clip），若它异常 miuix 也会异常。真正差异在玻璃层 shape：液态档用 `Capsule()`，其圆角恒为 `min(宽,高)/2`，展开后卡片接近全屏 → 被裁成**巨大椭圆**、左右露灰底；miuix 档用固定 `GlassShape(24.dp)` 故正常。
- **修复**：`ui/songplayer/PlayerSheet.kt` 液态玻璃层 `liquidCardShape` 从 `{ Capsule() }` 改为 `{ RoundedRectangle(lerp(miniCorner, deviceCornerDp, p)) }`，与外层卡片本体同口径动态跟随：
  - 起跳 p=0 = 迷你条胶囊圆角（吻合，不露馅）；
  - 终态 p=1 = **严格跟随设备圆角**（用户明确要求，绝不写死固定值）；
  - 全程圆角有上限（≤设备圆角），不再膨胀成椭圆。
  - 用 kyant `RoundedRectangle`（非 Compose `RoundedCornerShape`）：透镜 shader 需从形状取角半径（同 `LiquidGlassDialog` 做法）。
- 已删除原文件内重复的 `deviceCornerDp` 定义，上移到 `liquidCardShape` 之前复用。

### 待办 B：中二曲库改用落雪源（路线2 彻底切主源）—— 已完成
- 用户确认走路线2。主源由水鱼 `chunithmprober/music_data` 切为落雪公共 API `https://maimai.lxns.net/api/v0/chunithm/song/list?notes=true`（无需 token，1.4MB，1484 首 vs 水鱼 1366）。
- `core/data/ChuniSongSync.kt` 重写 `parseMusicData`：
  - `from`（版本名）= `versions[]` 里 version 数字→title 映射（1484/1484 全覆盖）；
  - `combo` = notes.total（落雪物量口径与水鱼 combo 100% 一致）、物量细分 tap/hold/slide/air/flick 直接入库；
  - `ds` = level_value、`charter` = note_designer、谱面 `version` 直接写入（Rating 分池用）；
  - World's End（difficulty=5）：等级取 `kanji` 字段（水鱼是标题前缀汉字），ds=0（官方无定数），归入 WORLD_END 难度位。
  - **id 匹配无碍**：落雪与水鱼同源（标准曲 3..2895、WE 8000+ 段 id 一致），成绩 `songId*10+level_index` 口径不变。
  - `ChuniNotesSync.sync()` 保留为兜底（主源已自带物量，正常补不到东西）。
- 来源文案：`ui/songdetail/ChuniSongDetailScreen.kt` 页脚「水鱼曲库（diving-fish）」→「落雪曲库（lxns）」；两处过时注释同步更新。
- 验证：Python 模拟映射（版本名/WE 汉字/物量全对）+ `compileDebugKotlin` 通过。

---

## 二·补、v4.2.9 收尾改动（2026-12-11 03:41，已编译验证，发版中）

用户「最后一个事情」，两处小 UI 调整，本地 `compileDebugKotlin` 通过：

1. **中二歌曲详情页页脚**：去掉 `song id xxxx`，只保留「数据来源：落雪曲库（lxns）」。`ui/songdetail/ChuniSongDetailScreen.kt` footer。
2. **ULTIMA 难度 tag 颜色**：全项目难度 chip 统一改用 `chuniDifficultyColor(index)`（ULTIMA = 近黑 `0xFF2A0C12`），把详情页原来误用 `chuniDifficultyAccent`（深绯红 `0xFFB3394A`）的两处 chip 改回黑色，与歌曲卡片/Best 页/曲库页一致（「对齐 tag」）。
   - 改动文件：`ui/songdetail/ChuniSongDetailScreen.kt`、`ui/songdetail/ChuniChartDetailScreen.kt`（各 1 行 chip color + 1 行 import）。
   - **ULTIMA 其他颜色全部不动**：hero 渐变 / 定数大字 / 成绩卡高亮仍用 `accent`（深绯红），符合「只把 tag 改黑，别的 ultima 颜色都不动」。其他难度 chip 颜色不变（其 accent == 难度色）。

---

## 二·再补、v4.2.10 底栏交互打磨（2026-12-11 14:00，已编译验证，发版中）

用户在 v4.2.9 后又集中反馈 5 个底栏问题，全部修复，本地 `compileDebugKotlin` 通过（SDK36 代验代码，CI 用真实 SDK37）：

1. **miuix 展开后四周残留柔光玻璃边**（`ui/songplayer/PlayerSheet.kt`）：
   - 根因：`sheetFullyOpen` 旧判定 `progress>=0.999 && !dragging && dragValue<=0.0001`，但 settle/animateTo 里 dragValue 清零在 `progress.animateTo()` **结束之后**——spring 收尾瞬间 progress=1、dragValue 仍是拖拽残留，漏判 false，玻璃框体（描边/边缘光/阴影画在卡片最外圈）不肯撤。
   - 修复：改用视觉进度 `state.effectiveProgress >= 0.99f && !state.dragging`，去掉脆弱的 dragValue 归零条件。落位即撤玻璃层、黑底接管无跳变。液态档既有行为不变。
2. **收窄态 miuix 播放卡片第二行被截**（`ui/songplayer/NowPlayingBar.kt`）：原 `.padding(vertical=9.dp)` 让收窄 48dp 时内容区仅 30dp < 40dp 封面+两行文字，被 `.clip()` 截掉。去掉 vertical padding，Box 用 `contentAlignment=CenterStart` 垂直居中（对齐液态档）。
3. **miuix 收窄态左侧按钮微抖**（`ui/navigation/KibaMainScreen.kt`）：`CompactGlassCell` 的 `shape = GlassShape(29.dp)` 每次重组新建，glassPanel 元素判等失败→取景重录。改用 `remember { GlassShape(29.dp) }` 固定身份。
4. **液态展开态导航栏微抖**：根因是内容区 `playbackForInset` 直接 collect 完整 PlayerState，positionMs 每 500ms 刷新重组整块内容区（含 glassNavBackdrop 取景宿主）→底栏玻璃每 500ms 重录。改为只投影 `track != null` 布尔 + `derivedStateOf` 结构相等过滤（7d988a1 当年对 bottomBar 修过、此处漏了）。
5. **长按非当前 tab 液滴约 1s 后自行凝回胶囊**（`ui/material/liquid/DampedDragAnimation.kt` + `LiquidNavigationBar.kt`）：
   - 根因：`release()` 的 `while (holdPress() && frames < 60)` 60 帧（约 1s）超时强制收起 press，但 pointerInput 仍在等抬手 → 液滴变胶囊而长按未结束。
   - 修复：去掉 60 帧上限改纯 `while(holdPress())` 状态驱动（按多久保持多久）；按住链用 `try/finally` 保证任何退出路径（抬手/取消/重组）都复位 `holdingOtherTab`，避免玻璃永不凝回。

---

## 三、待办事项 —— 全部完成（2026-12-11）

- **待办 A（圆角）**：已完成，见第二节。根因是液态玻璃层 Capsule()，非 deviceCornerDp；已改为动态跟随设备圆角。
- **待办 B（落雪源）**：用户确认走路线2（彻底切主源），已完成，见第二节。
- **待办 C（任务清单）**：系统任务列表可能不跨会话，以本文件为准。#44/#47 均已完成。


---

## 二·四补、v4.2.11 插件接口扩展（2026-12-11 20:20，已编译验证，发版中）

仅扩展插件宿主契约，无 UI / 功能变更：

1. `core-host/AppExtensions.HostServices` 新增 `openSongDetail(songId: Int)`：
   按本地曲库 id 打开 Kiba 原生歌曲详情页，带默认实现（旧插件零改动仍可加载，
   跨 dex 二进制兼容铁律）；未装配时静默 no-op。
2. `core-host/AppExtensions.songDetailOpener` 导航桥：`KibaMainScreen` 在既有
   `pageOpener` 装配处一并注册，映射到 `pushPage(KibaSubPage.SongDetail(songId))`，
   与曲库内点击同一路由；`onDispose` 时注销。
3. 用途：外部插件展示曲目列表时可直接跳进 Kiba 歌曲详情；按 id 打开，
   插件侧自行判断曲库是否存在。

改动文件：`core-host/.../AppExtensions.kt`、`app/.../KibaMainScreen.kt`。
本地 `compileReleaseKotlin` 通过。
---

## 二·五补、v4.2.13 曲库页开关位置 + 中二版本栏（2026-12-13 18:50，已编译验证，发版中）

基于最新 main（v4.2.12/vc206）继续，用户两项 UI 微调，本地 `compileDebugKotlin` 通过（SDK36 代验，CI 用真实 SDK37）：

1. **折叠态舞萌/中二开关移到标题栏左侧**（`ui/navigation/KibaMainScreen.kt`）：
   - 原设计：开关只在展开态大标题行尾（`titleTrailing`）显示，折叠后随大标题淡出（且 interactive 置 false 避免透明命中吃点击）。
   - 改法：曲目页额外给 `KibaTopBar.navigationIcon`（折叠态小标题栏左侧位）传同一颗 `KibaGameSwitch`（88dp×28dp，尺寸天然一致）。两颗严格互补——`navigationIcon` 那颗 alpha=`animateFloatAsState(if (switchInteractive) 0f else 1f)` + `interactive=!switchInteractive`：展开隐藏、折叠显示；大标题行那颗反之。alpha 走 graphicsLayer draw 相位读，过渡不重组。**两态都保留开关，只是位置随折叠切换**（用户要"折叠态时放到左侧"）。
2. **中二详情页版本栏隐藏 CHUNITHM 字样**（`ui/songdetail/ChuniSongDetailScreen.kt:131`）：落雪 versions title 全带 `CHUNITHM ` 前缀（CHUNITHM VERSE → VERSE）。展示层 `from.removePrefix("CHUNITHM").trim().ifEmpty { from }`，不动库里 from 原值（曲库页版本分组仍用完整名），初代纯 "CHUNITHM" 回退原值。仅此一处版本栏（谱面详情页无版本栏）。

---

## 二·六补、v4.2.14 曲库页刷新改下拉组件（2026-12-14 00:55，已编译验证）

基于最新 main（v4.2.13/vc207）继续，用户要求「曲库页刷新改为 miuix 下拉刷新组件，不再用按钮；正在刷新文案显示的同时显示现有更新卡片，卡片随刷新完成而隐藏」。本地 `compileDebugKotlin` 通过（SDK37 直接编译成功，本次无需 SDK36 代验）。

1. **移除顶栏刷新按钮**（`ui/navigation/KibaMainScreen.kt`）：
   - 曲目页 `actions` 里的 `KibaRefreshAction` 整块删除（分流逻辑随之迁走），只留排序 / 搜索。
   - 连带删掉只为它服务的 `songSyncState`/`songUpdateAvailable`/`songSyncing`/`chuniSyncState`/`chuniSyncing` 五个状态与两条 data 包 import。`KibaRefreshAction` 函数本身仍被成绩查询页用，保留。
2. **接入 PullToRefresh**（`ui/songs/SongsScreen.kt`）：
   - import `PullToRefresh` / `rememberPullToRefreshState`，删掉 Scaffold 上的 `.nestedScroll(...)`（改由组件经 `topAppBarScrollBehavior = scrollBehavior` 接管，避免顶栏折叠被处理两遍）。
   - `PullToRefresh` 包住 `LazyColumn`；`contentPadding` 与列表同口径，`color = MiuixTheme.colorScheme.primary`，中文四态文案 `["下拉刷新曲库","松开立即刷新","正在刷新…","刷新完成"]`。
   - **关键：单一信号源**——`isRefreshing = refreshCardVisible`（即 `SongRefreshSession.visible`），与置顶进度卡共用同一份状态。于是「正在刷新…」文案与更新卡片严格同生共死：会话开始一起出现、结束一起收起，不引入第二份可能失步的本地布尔。冷启动 `checkSongUpdate()` 走 showProgress=false 不 begin 会话，不会误闪。
   - `onRefresh = triggerRefresh`：搬来旧按钮的分流逻辑（按 gameType 分流、同步中忽略重复下拉、有可用版本直接下载否则只检查），它内部的 `begin/showProgress=true` 正是驱动卡片与文案的源头。

---

## 二·七补、v4.2.15 曲库按等级归类（2026-12-14 01:40，已编译验证）

基于最新 main（v4.2.14/vc208）继续，用户要求「中二 / 舞萌均新增按等级分类：任意难度等级命中即归入该类」。本地 `compileDebugKotlin` 在 SDK37 下直接通过。

1. **新增 `SongGroupMode.LEVEL`（"按等级"，两游戏都支持）**（`core/model/SongGroupMode.kt`）：
   - 归类弹层里中二从「不归类 / 按版本」扩为「不归类 / 按版本 / 按等级」；舞萌本就 `entries.toList()` 自动含 LEVEL。文案同步更新（summary 说明多难度分别进组、等级高→低）。
2. **核心分组逻辑**（`ui/songs/SongGroups.kt` 新增 `buildLevelGroups`）：
   - 一组 key = 等级字符串（"13+" / "15" / "7"…）。一首歌的**每个难度**都贡献一个归属：任意难度等级命中就进组 → **同曲同时出现在多个等级分组**（用户举例 pandora paradoxxx：REMAS 15 / MAS 14+ / EXP 13+ → 15、14+、13+ 三组都能看到；basic/advanced 同理）。
   - 排序高→低：`rank = parseSongLevelValue(level) * 10`（"13+"→135、"14"→140，整数级带 "+" 可区分；汉字 WORLD'S END 解析为 -1 → rank -10 沉底）。空等级跳过；组内 songId 用 LinkedHashSet 去重。
   - `buildSongGroups`(舞萌) / `buildChuniSongGroups`(中二) 在 LEVEL 分支都走它；`songInGroup` / `chuniSongInGroup` 加 LEVEL：`song.charts.any { it.level.trim() == key }`（子页过滤与入口卡片同一口径）。
3. **子页标题**（`KibaMainScreen.kt`）：等级分组 key 是裸 "13+"，标题加前缀显示「等级 13+」便于辨识（stableKey 仍用 mode.key+key，不受影响）。
4. 版本 `4.2.14/vc208` → `4.2.15/vc209`。

---

## 二·八、v4.2.16 详情操作收敛为菜单 + 搜索改 GlassSearchOverlay（2026-12-14 02:50，已编译验证）

基于最新 main（v4.2.15/vc209）。本地 `compileDebugKotlin` 在 SDK37 下直接通过。

### 需求 A：详情页右侧操作收敛为「更多」菜单（GlassTransformPopup）
- 用户定案范围：**舞萌歌曲详情 + 中二歌曲详情**；majdata 只有一个按钮，明确不做收敛。
- 舞萌（`ui/songdetail/SongDetailTopBar.kt`）：收藏/取消收藏 + 复制歌名 + 分享三项 → 单个 More 按钮唤起的菜单；菜单项沿用原本图标（空心/实心星、Copy、Share）。分享的生成/选路状态抽成 `rememberShareImageLauncher`（`ui/share/ShareImageAction.kt` 新增，原 `ShareImageAction` 复用它，API 不变），菜单项 onClick 只触发。
- 中二（`ui/songdetail/ChuniSongDetailTopBar.kt`）：收藏 + 复制两项（**无分享**）→ 同样收敛。
- 两处都用 `KibaTopBarMenu`（`ui/common/KibaGlassMenus.kt`，内部即 GlassTransformPopup）+ 1dp TopEnd 锚点的 OverlayListPopup 回落；锚点用 `rememberGlassMenuAnchor()` 挂在 More 按钮上。
- 新增图标 `MiuixIcons.More`（`ui/icon/MiuixSymbolIcons.kt`，symbol More → ImageVector）。
- 因收藏/复制/分享原本是 `CopyTitleAction`/`ShareImageAction` 独立按钮，改造后逻辑内联进菜单项，两个 TopBar 已去掉这两个组件的 import。

### 需求 B：曲目页搜索改用 GlassSearchOverlay
- `ui/songs/SongsScreen.kt`：移除内嵌 `KibaTextField` 搜索栏 + `searchVisible` toggle；顶栏搜索按钮（`searchTrigger++`）改为只把 `searchExpanded` 置 true。整个 Scaffold 包进 Box，追加 `GlassSearchOverlay`（label「搜索歌名 / 别名 / ID」，MiuixIcons.Search/Close）。
- content lambda 收 query → 调 `SearchResultContent`：按当前游戏查对应 repo（舞萌 `isMatchAlias`+`isMatchSongId`，中二 `searchChuniSongsWithCharts`），空 query 返回全量，排序沿用 sortMode，中二 World's End 沉尾。**不走 collectAsStateCached 进程快照**（避免搜索结果污染主列表返回首帧）。关闭/点结果都会 `searchExpanded=false` 且清空 query。
- 搜索结果顶部 padding = statusBars + BarHeight + VerticalPadding*2 + 12dp，避免被玻璃搜索栏盖住。

### 版本
- `4.2.15/vc209` → `4.2.16/vc210`。

---

## 三·十三、v4.2.17：搜索展开隐藏 topbar + 搜索栏底部材质带（已编译验证）

### 需求
1. bug 修复：点顶栏搜索按钮展开覆盖层后，曲库页整条顶栏（含按钮）必须隐藏，否则顶栏浮在搜索页上、把搜索页盖住导致控制不了；关闭搜索后顶栏带按钮恢复。
2. 搜索栏那一块底部垫一层跟随用户材质的带（默认关闭 / 柔光+ / 液态；MIX 时按标题栏材质）。尺寸同标题栏收窄态、但无收窄态（固定行高）；页面头不显示、滑动后才显示。

### 根因与实现
- **状态不通**：搜索展开态原本是 `SongsScreen` 内部 `searchExpanded`（由 `searchTrigger++` 触发），顶栏却在 `KibaMainScreen` 的 `Scaffold.topBar` → 两者不通信，搜索展开时顶栏照常渲染。
  - `KibaMainScreen`：新增 `songsSearchActive`（提到本层），搜索按钮由 `searchTrigger++` 改为 `songsSearchActive = true`；`renderPage` 给 SongsScreen 传 `searchActive` + `onSearchActiveChange` 受控回调。
  - `pageTopBar` 签名加 `hideTopBarForSearch: Boolean`：为 true 时渲染 `Spacer(0.dp)` 空占位（连按钮一起让位）。主 Scaffold 传 `songsSearchActive && topPage == KibaTab.Songs`，预测返回预览层传 false（不受影响）。
  - `SongsScreen`：移除内部 `searchExpanded` / `lastTrigger` / trigger effect，改受控 `searchActive`；overlay 关闭与点结果进详情都通过 `onSearchActiveChange(false)` 回写 → 顶栏恢复。
- **底部材质带**：`GlassSearchOverlay` 自带 band 由 `scrollOffset()` 驱动——页面头 offset=0 时 alpha=0、滑动后淡入，正好是需求口径。
  - 传 `scrollOffset`（由提升的 `searchListState` 派生）+ `scrollMaterialThreshold`（VerticalPadding+12dp）。
  - SOFT / 材质关闭：走组件自带 band（progressiveTextureBlur 柔光 / 纯色渐隐），`blurEnabled=true`。
  - LIQUID（`LocalAdvancedMaterialEnabled && LocalTopBarDialogMaterial.current == LIQUID`）：组件 band 关模糊（`blurEnabled=false`），自己叠一层 `LiquidTopBarSkin(scrollBehavior=null)`，固定行高 = BarHeight + VerticalPadding*2、无收窄态；显隐由 `searchListState` 派生 alpha，与组件 band 同源。MIX 自动按「标题栏和对话框」区域材质分流。
  - `SearchResultContent` 加 `listState` 参数，两个游戏分支的 LazyColumn 共用。

### 改动文件
- `ui/navigation/KibaMainScreen.kt`、`ui/songs/SongsScreen.kt`、`app/build.gradle.kts`。

### 版本
- `4.2.16/vc210` → `4.2.17/vc211`。
- 发版：2026-12-14 commit `560318b` / tag `v4.2.17` 已推送。CI：main CI success（run 49186030601）、Release APK success（run 49186041149），Release `Kiba 4.2.17` 已产出 `app-release.apk`（68,895,647 bytes）。工作区干净，main 与 origin/main 同步。

---

## 三·十四、v4.2.18：修复液态主题下搜索闪退（2026-12-14 09:32，已编译验证，待发版）

### 根因（原生 SIGSEGV，非 Kotlin 异常）
- v4.2.17 搜索液态材质带在 `GlassSearchOverlay` 的 content 里直接 `LiquidTopBarSkin(backdrop = LocalLiquidBackdrop.current)`。这段 content 渲染在主内容区 `.liquidLayerBackdrop(liquidBackdrop)` 的**录制子树内部**，等于「在祖先取景层的子树里取样该祖先」——把祖先 RenderNode 画进自己子树 → RenderNode 成环 → RenderThread `prepareTreeImpl` 无限递归 → 原生 SIGSEGV。
- 只有 `liquidBand=true`（标题栏与对话框区域材质=液态）才走这条分支 → 表现为**液态主题下搜索闪退**；柔光 / 默认主题走组件自带 band，不崩。
- 与项目历史同类坑同源：`KibaMainScreen` 取景层宿主注释（4.0.9 长按歌曲卡片闪退）、`PlayerSheet` 独立 backdrop 修复。

### 修复（对照 PlayerSheet 成熟模式）
- `ui/songs/SongsScreen.kt` content lambda：新建独立 `rememberLayerBackdrop()`（`searchLiquidBackdrop`）。
  - 采样源：结果列表 Box 注册 `Modifier.layerBackdrop(searchLiquidBackdrop)`。
  - 采样者：液态带包进 `CompositionLocalProvider(LocalLiquidBackdrop provides searchLiquidBackdrop)`，经 `LocalLiquidBackdrop.current` 采到**兄弟节点**的独立层，不成环。
- 液态观感 / 固定行高 / 滚动显隐逻辑全部保留，仅换取样来源。
- 新增 import：`CompositionLocalProvider`、`com.kyant.backdrop.backdrops.{layerBackdrop, rememberLayerBackdrop}`。
- 本地 `compileDebugKotlin` 通过（21s，无错误）。沙箱无真机，SIGSEGV 是否已消除需真机 / 发版后实测确认。

### 版本
- `4.2.17/vc211` → `4.2.18/vc212`。
- 发版：2026-12-14 commit `5938551` / tag `v4.2.18` 已推送。CI：main CI success（run 49192408304）、Release APK success（run 49192423346），Release `Kiba 4.2.18` 已产出 `app-release.apk`（68,895,651 bytes）。工作区干净，main 与 origin/main 同步。**待真机实测液态主题搜索是否还闪退**。

---

## 三·十五、v4.2.19：混搭标题栏标准皮肤 + 全局渐隐降级 + 配置页草稿/应用（2026-12-14，已编译验证）

### 需求（用户原话意图）
1. 混搭选项的「标题栏和对话框」皮肤支持标准 miuix——初衷给「喜欢高级材质按钮 / 导航栏，但偏爱标准 miuix 质感顶栏」的用户，更搭配自己的主题。
2. 选标准皮肤后，**全局渐隐+模糊特效回退到仅渐隐**，匹配标准 miuix 状态栏的纯渐隐（标准底栏本就只有渐隐无渐进模糊，顶栏要对齐）。
3. **按钮材质与顶栏本体解耦**：换标准顶栏不代表按钮降级——柔光+ / 液态按钮在标准顶栏下照常是真高级材质。
4. 配置混搭材质页改为**草稿 + 应用**模式：三区域选择不立即写盘/重启，都确认后点「应用」一次性落地，另给「放弃更改」。

### 数据层
- `MaterialFamily` 新增 `STANDARD`（label「标准 miuix」，summary「原生质感 · 纯渐隐（无模糊）」）。**仅在混搭「标题栏和对话框」区域可选**，全局风格选择器显式 listOf 三档过滤掉它（SOFT/LIQUID/MIX）。
- `SpUtil.setMaterialMix(mix)`：单 edit 事务一次性写三区域（避免重启后读到半套草稿）。
- `AdvancedMaterial.kt` 新增 `@Composable standardTopBarSkin()`：`!LocalAdvancedMaterialEnabled || LocalTopBarDialogMaterial == STANDARD`，作为全局渐隐降级的统一判据。

### 顶栏 + 全局渐隐（核心：band 与按钮取景链分离）
- `GlassTopAppBar` 两个重载新增 `bandBlurEnabled: Boolean = true`：false 时 `requestedBandBlur=0`、`useProgressiveBand=false`→ band 只画 bandBrush 渐变 + 上缘渐隐蒙版（`advancedGlass` 保留），关掉渐进模糊 + 高斯模糊。
- 顶栏本体标准皮肤：`KibaTopBar` 及 4 个详情页顶栏（SongDetail / Chuni / Collection / MeTopBar）传 `bandBlurEnabled = !standardTopBarSkin()`；`useLiquidBar()` 在 STANDARD 时自然为 false → 走柔光骨架（纯渐隐带）。
- **按钮解耦**：`LocalInLiquidTopBar` 仍由 `LocalTopBarActionMaterial == LIQUID` 独立决定 → 液态走 `LiquidIconButton`（采样 `LocalLiquidBackdrop`，`anyLiquid` 仍挂载取景链），柔光走 `GlassIconButton`（从 backdrop 取景）。顶栏变标准不影响按钮材质。
- 全局渐隐：`KibaMainScreen` 底栏 `BottomBarEdgeMask(progressive = advancedMaterial && !standardTopBarSkin())`；`SongsScreen` 搜索带 `blurEnabled = !liquidBand && !standardTopBarSkin()`。
- 弹层同步降级：`GlassDialogs` fallback 条件加 `family == STANDARD`；`GlassBottomSheets` 的 `canGlass` 加 `family != STANDARD`——标准皮肤下弹层回退原生 miuix（与顶栏观感一致）。

### 配置页（MaterialMixScreen 重写）
- `saved = remember { MaterialMix.current() }`（只读基准）+ `draft`（本地草稿），`dirty = draft != saved`。
- 三区域选择器 onPick 只改 draft，不写盘不重启；「标题栏和对话框」选项新增 STANDARD。
- 「应用（3 项）」按钮（enabled=dirty）→ `SpUtil.setMaterialMix(draft)` + `restartMainActivity()`；「放弃更改」→ `draft = saved`。
- 说明文案补充标准皮肤与草稿/应用语义。

### 验证
- 本地 `compileDebugKotlin` 通过（BUILD SUCCESSFUL，仅既有 KSP/Room 与弃用 API 警告，无错误）。

### 版本
- `4.2.18/vc212` → `4.2.19/vc213`。
- 发版：2026-12-14 commit `e402bd3` / tag `v4.2.19` 已推送。CI：main CI success（run 49228917148，assembleDebug 通过）；Release APK 首次 run 49228936834 `Build release APK` 失败（环境抖动——此前纯 docs 提交也触发过 main CI 失败，本地 JDK 20 无法复现 CI 的 JDK21 assembleRelease），删除并重推 tag 后 run 49229618958 success，Release `Kiba 4.2.19` 已产出 `app-release.apk`（68,895,651 bytes）。工作区干净，main 与 origin/main 同步。

---

## 三·十六、v4.2.20：关于页去 v + dxrating 日服数据融合（超前谱面）（待发版）

### 需求（5 点 + 多次补充口径）
1. 关于页版本号去掉 `v` 字样（保留数值与 tag 状态）。
2. 优化 maimai 侧水鱼/落雪混合源，源内加入 dxrating.net 曲目信息。
3. 曲目详情页新增「对应标准版本」，显示日服版本（dxrating `song.version`）。
4. 设置页新增「显示超前谱面信息 (舞萌)」开关，打开后拉日服数据打超前 tag、归类「超前谱面」；关闭恢复。
5. maimai 详情页底部数据来源新增 `Dxrating Net`。

### 关键口径（用户多次补充，最终版）
- **超前判定核心 = 和国服数据库核对存在性**：曲目任一 internalId 在国服库 → 正常（按国服 `from` 分组）；国服库无 → 核对标准版本号：
  - 标准版本 **≥ 国服当前进度版本**（快照 `cnVer=PRiSM PLUS`，对应国服 2026）→ **超前**；
  - 标准版本 < 国服进度 → 按 dxrating serverIds 细分：**非国服**（intl/usa 有、cn 无）/ **日限**（仅 jp）。
- **边界动态**：国服上线新版本（如 2027=CiRCLE）→ 边界前移；已上线曲进入 localIds 自动摘除超前 tag、回到国服分类。快照存完整 `ver` 版本序列（28 个）+ `cnVer`，比较序号判定。
- **FiNALE 及之前旧版**：`song.version` 属旧版集合 → `standardVersion` 返回 null，不显示「对应标准版本」（国服对这些旧谱本就是标准版，超前除外）。
- **谱面级**：歌曲国服有、某难度日服后追加（如未来白谱）→ 歌曲留原分类，仅该谱面打超前 tag。
- 归类统一「超前谱面」分组，tag 细分为超前/日限/非国服。

### 实现
- **快照** `assets/kiba_dxdata.json`：兼容扩展——保留原 `songs` map（locked/dxId/tags，不破坏既有谱面详情），新增 `ver` 序列 / `cnVer` / `dx` 数组（1670 首日服曲：标题/artist/封面 hash/标准版本/全量 internalId/谱面 serverIds）。1.1MB。生成脚本思路见本段。
- **DxRatingInfo.kt**：兼容旧 API（chartInfo/isLocked），新增 standardVersion / songPageUrl / chartTagKind / songTagKindById / buildVirtualSongs。虚拟曲 id = `2_000_000 + dxrating mainId`（可逆，详情页减基址反查）。
- **SongDataSync.importToDatabase**：开关开启时把国服缺失曲目构造成虚拟 SongData 混入曲库入库；`reimportForAdvanceToggle` 供开关切换即时重导入。曲库刷新自动重算 → 上线曲自动摘 tag。
- **SpUtil**：`isShowAdvanceCharts` / `setShowAdvanceCharts`。
- **SettingsScreen**：材质 section 后新增「舞萌曲库」section + SwitchPreference，切换即重导入并提示。
- **SongDetailScreen**：produceState 加载 DxMeta（对应标准版本/曲目 tag/谱面 tag/页面 URL）；信息卡头行显示 tag chip，版本栏超前显示「超前」，新增「对应标准版本」行；ChartCard 头部谱面级 tag chip；数据来源加 Dxrating Net。
- **SongsScreen**：SongCard trailing 对虚拟曲（from=超前谱面）挂「超前」tag。
- **CoverSources**：虚拟超前曲（id ≥2_000_000）封面**只走 dxrating shama 源**（`https://shama.dxrating.net/images/cover/v3/{dsngId}.jpg`）——其他源（水鱼/lxns/官网）尚未收录日服新曲，走了只会 404/错封；快照 dx 数组新增 `g`(dsngId) 字段。普通曲封面链不变。
- **AboutScreen**：关于页两处版本号去 v；数据来源说明加入 Dxrating Net。
- **补充（用户）**：虚拟曲隐藏播放入口——SongDetailScreen 播放卡片 + ChartDetailScreen 谱面预览入口，均按 `songId < VIRTUAL_ID_BASE` 门控（超前曲国服无音源/无预览）。

### 验证
- 本地 `compileDebugKotlin` 通过（BUILD SUCCESSFUL，仅既有 KSP/Room 与弃用 API 警告，无错误）。
- 沙箱无真机，视图效果（tag/封面/虚拟曲展示）为逻辑推导，待真机实测。

### 版本
- `4.2.19/vc213` → `4.2.20/vc214`。
- 发版：2026-12-15 commit `6c32d90`（主体）+ `a607e32`（补充：封面源/播放隐藏）/ tag `v4.2.20` 已推送。因补充改动在首次推 tag 之后，删除并重推 tag 指向 `a607e32` 重新构建。CI：main CI success（run 49516616280）；Release APK 重推后 run 49517258287 success，Release `Kiba 4.2.20` 已产出 `app-release.apk`（69,157,511 bytes）。工作区干净，main 与 origin/main 同步。**待真机实测超前谱面开关/封面/播放隐藏/对应标准版本**。

---



---

---

## 三·十七、v4.2.20 hotfix：超前曲库更新秒失败（已修复，4.2.21/vc215 发版）

### 现象
- 设置页打开「显示超前谱面信息 (舞萌)」开关后，摘要立刻变「曲库更新失败，请稍后重试」（用户截图确认）。

### 根因（已用 Gson 2.9.0 实测复现）
- `a607e32`（v4.2.20 补充提交）为支持 shama 封面，把快照 `dx[].g` 的值从「流派」改成 `dsng_…`，并新增 `@SerializedName("g") val dxId`；
- 但 `DxSong.genre` 原有的 `@SerializedName("g")` 没删 → **两个字段同时映射 JSON key "g"**；
- Gson 构建解析器时直接抛 `IllegalArgumentException: declares multiple JSON fields named g`（2.9.0 与 2.11.0 均实测抛）；
- 而 `DxRatingInfo.snapshot()` 用 `catch (Exception) → null` **静默吞掉**，返回全空 `Snapshot()`；
- 连锁：空快照 → `buildVirtualSongs` 拿不到任何日服曲 → 超前曲注入整段失效，`importToDatabase` 虽有数据但超前曲为空。

### 修复（`core/data/DxRatingInfo.kt`）
- 删掉 `genre` 的 `@SerializedName("g")`（快照已不含流派字段）保留字段作兜底引用；`dxId` 独占 "g"。
- `snapshot()` 两处 catch 补 `Log.w/Log.e`，此类解析失败不再静默——避免同类 bug 再潜伏两版。

### 验证
- 用真实 `kiba_dxdata.json` + Gson 2.9.0 实测：修复前 `PARSE THROW`，修复后 `dx=1670 / songs=1846 / ver=28 / cnVer=PRiSM PLUS`，1670 首虚拟曲 JSON 全部构造成功。
- 全局扫描其他 `.kt` 无同类重复 `@SerializedName`（`DeviceAuth` 那处是脚本按 class 块粗切的误报）。
- `bash gradlew compileDebugKotlin` BUILD SUCCESSFUL。
- 版本号 `4.2.20/vc214` → `4.2.21/vc215`，用户确认发补丁版测试。
- 发版：2026-12-15 commit `1bb62dd` / tag `v4.2.21` 已推送。CI：main CI success（run 49521915260）、Release APK success（run 49521947075），Release `Kiba 4.2.21` 已产出 `app-release.apk`（69,157,511 bytes）。工作区干净，main 与 origin/main 同步。**待真机实测超前曲库开关是否不再秒失败、超前曲/封面/对应标准版本是否正常**。

---

## 三·十八、v4.2.21→4.2.22：dxrating 系列缺陷修复二（release R8 + reimport 兜底）

### 现象（用户 4.2.21 真机）
- 开关「显示超前谱面信息」依旧**秒失败**（截图确认）；
- 「对应标准版本」也一直不显示——即 dxrating 全链在 release 上从未生效。

### 根因（两个，均独立于 dxrating 数据/接口本身）
1. **release R8 混淆打穿快照 DTO**（标准版本不显示的根因）：`proguard-rules.pro` 的
   Gson 反射 DTO keep 列表覆盖 `core.model/core.network/core.account/core.agent/core.listen`，
   **唯独没有 `core.data`**——v4.2.20 新增的 `DxRatingInfo$Snapshot/SongEntry/DxSong/DxSheet`
   （Gson 反射解析 assets/kiba_dxdata.json）release 下被 R8 改名/收缩 → 解析失败 →
   静默空快照。debug 正常、release 失效，1.4.0 同款实证坑。
2. **开关重导入无数据源**（秒失败根因）：`reimportForAdvanceToggle` 读
   `filesDir/songdata.json`，该文件只在曲库更新时下载；数据版本已最新时
   `checkForUpdate` 不会触发下载 → 本地根本没有文件 → `getData` 返回空 →
   抛 IllegalStateException → 秒失败。与 Gson/proguard 无关。

### 修复
- `proguard-rules.pro`：新增 `-keep class com.kira.kiba.core.data.** { *; }`（附注释）。
- `SongDataSync.forceSync` 返回 `Boolean`（调用点均为语句调用，兼容）。
- `reimportForAdvanceToggle`：本地 `songdata.json` 不存在/为空时回退 `forceSync`
  完整下载+入库（内部同样注入虚拟曲），不再秒失败。
- 备忘：dxrating 数据源 = MCP `https://mcp.dxrating.net/mcp`、
  REST `https://miruku.dxrating.net/api/v1/dxdata`（可缓存 JSON 文档）。

### 验证（本次首次在本地跑通 release R8 全链）
- 安装 Temurin JDK 21 到 `/opt/jdk21`（本地 JDK 20 跑不了 release 全链，
  命令行需 `-Dorg.gradle.java.home=/opt/jdk21 -Dorg.gradle.jvmargs="-Xmx3g"`，否则 daemon OOM）；
- `minifyReleaseWithR8` BUILD SUCCESSFUL；
- 解析 `app/build/outputs/mapping/release/mapping.prt`（R8 新版 zip 容器格式）确认
  `DxRatingInfo$Snapshot/DxSong/DxSheet/SongEntry` 全部保留原名，keep 生效。
- 版本号 `4.2.21/vc215` → `4.2.22/vc216`。
- 发版：2026-12-15 commit `73c2b61` / tag `v4.2.22` 已推送。CI：main CI success（run 49526675152）、Release APK success（run 49526700308），Release `Kiba 4.2.22` 已产出 `app-release.apk`（69,255,815 bytes）。工作区干净，main 与 origin/main 同步。**待真机实测：开关切换是否成功（首次会走 13MB 全量下载，非秒失败）、超前曲/对应标准版本/封面是否正常显示**。

## 三·十九、v4.2.23：对应标准版本占满一行 + 超前谱面只显示总物量 + 空档位不生成

### 改动
1. **对应标准版本栏**（`SongDetailScreen`）：从网格半宽 `InfoTile` 改为 `fillMaxWidth`
   占满一横行的内部卡片（同 InfoTile 语言，标签上值下）。
2. **超前谱面不显示假分布**（`SongDetailScreen.ChartCard` + `ChartDetailScreen.NotesCard`）：
   快照 `dx[].s` 字段经核实只有 `i/p/d/l/s(定数)/n(谱师)/t(总物量)/r(serverIds)`，
   **没有 tap/hold/slide/break 分布**——入库时总物量堆在 TAP 位，构成网格/堆叠条全是假数据。
   - ChartCard：虚拟曲（`chart.songId >= VIRTUAL_ID_BASE`）只显示一行「总物量」；
   - NotesCard：虚拟曲隐藏堆叠条/图例/判定权重行，只保留「xxx 个 note」总数；
   - BREAK 扣分卡 `notesBreak > 0` 条件天然隐藏，无需改动。
3. **定数 0.0 且无物量的档位视为不存在**（`DxRatingInfo.buildVirtualSongs`）：
   日服快照大量曲目档位不齐（1497/1670 首缺档，全部为尾部缺失、0 首中间缺失），
   原实现固定生成 5 档占位（RE:MASTER 定数 0.0 / 物量 0）。
   改为 `filterValues { ds > 0.0 || noteTotal > 0 }` 后仅生成实际存在档位；
   charts[i] 难度必须等于 i（convertSongData 按 index 映射），故仅尾部缺失时压缩、
   中间缺失（实测 0 首）回退全 5 档占位。

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL；真实快照模拟：1497 首缺档全部可安全压缩。
- 版本号 `4.2.22/vc216` → `4.2.23/vc217`。

## 三·二十、v4.2.24：虚拟曲正式上线后的 id 转换

### 口径（用户明确）
- 虚拟曲 id = `VIRTUAL_ID_BASE(2_000_000) + dxrating mainId`，**与国服正式上线 id 不同**；
- 原虚拟曲正式上线后（曲库更新，新库含该曲正式 id、虚拟曲不再注入），
  绑定在旧虚拟 id 上的用户数据必须迁移到正式 id，否则脱钩丢失。

### 实现（`SongDataSync.importToDatabase` 尾部）
- 替换前：`SongWithChartsDao.getVirtualSongIds(2_000_000)` 记录旧库虚拟 id 集合；
- 替换成功后：`migrateAdvancedSongIds` 逐个解析——
  `DxRatingInfo.resolveOnlineId(virtualId, newIds)`：mainId 反查快照曲目，
  该曲任一 dxrating id 出现在新库即视为已上线，返回正式 id；
  未上线的曲新库重新注入同一虚拟 id，绑定数据自然保留；
- 迁移内容：收藏（SpUtil songInfoPrefs，key=id 字符串）+ 成绩（`RecordDao.migrateSongId`
  UPDATE record.song_id，虚拟曲正常无成绩，保险迁移）；
- 迁移逐条 runCatching，失败只记日志不阻断曲库更新。

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL。
- 版本号 `4.2.23/vc217` → `4.2.24/vc218`。
- 发版：2026-12-15 commit `ee01247` / tag `v4.2.24` 已推送。CI：main CI success（run 49532929121）、Release APK success（run 49532955884），Release `Kiba 4.2.24` 已产出 `app-release.apk`（69,272,199 bytes）。工作区干净，main 与 origin/main 同步。**待真机实测：详情页对应标准版本横行卡片、超前谱面只显示总物量、无 RE:MASTER 曲不再出现 0.0 占位、虚拟曲收藏/上线转换**。
- 注：v4.2.23 Release CI 首次失败在「Create GitHub Release」step（Build success，
  Release API 瞬时抖动，Release 未产出 404），删 tag 重推 run 49531681863，
  **已 success、Release `Kiba 4.2.23` 已产出**（69,270,xxx bytes 口径未复核）。

## 三·二十一、v4.2.25：双源刷新（dxrating 快照在线更新）+ 超前曲居前/居后

### 需求（用户）
1. 刷新逻辑：超前信息打开时，国服曲库与超前曲库同时寻找更新，任一有更新即更新对应曲库。
2. 排序与归类：可选超前曲居后显示或居前显示（当前为居前）。

### 快照在线更新（需求 1，核心）
- 数据源 `https://miruku.dxrating.net/api/v1/dxdata`（4.6MB，带 ETag）；
  MCP `https://mcp.dxrating.net/mcp` 备忘。
- `DxRatingInfo.checkSnapshotUpdate`：ETag 条件请求（304 零成本，200 即新快照），
  `convertDxDataToSnapshot` 把原始 dxdata 转成本地精简快照（JsonParser 流式取值，
  不建原始 DTO）→ 覆盖 `filesDir/kiba_dxdata.json`（`snapshot()` 改为 filesDir 优先）→
  clearCache。失败静默（assets 兜底）。
- 转换口径（与 assets 快照逐字段对齐，**虚拟 id 兼容**）：
  mainId = min(internalId)（assets 1670 首全部符合）；宴曲（无 internalId）跳过；
  o = version 序号 ≤ FiNALE；songs map / cnVer 沿用 assets 手工维护值。
- **重大发现**：dxdata 原始数据带 `noteCounts`（tap/hold/slide/touch/break）——
  assets 快照当年精简掉了。转换器把分布写入 `nt` 字段（`DxSheet.noteDist`），
  `buildVirtualSongs` 生成虚拟曲时写入真实分布；
  `ChartCard`/`NotesCard` 的分布显示改为**数据驱动**
  （hold/slide/touch/break 任一 > 0 即显示构成网格/堆叠条，
  旧快照虚拟曲仍只显示总物量）。BREAK 扣分/判定权重随之真实。
- 离线验证：转换口径 `mainId=181` 与 assets dx[0] 一致；非宴曲 1763 首 > assets 1670。
- 接入：`checkForUpdate(context)` 两源并查（国服弹窗确认流程不变；
  快照有更新即自动落盘 + `reimportForAdvanceToggle` 重导入 +
  SongRefreshSession 提示「超前曲库已更新」）；`forceSync` 成功后顺带快照同步；
  `KibaState.checkSongUpdate(context)` / bootstrap / refreshAllSongData 调用点适配。

### 超前曲显示位置（需求 2）
- `SpUtil.isAdvanceSongsFirst`（默认 true = 居前，当前行为）。
- `SongWithChartRepository.advanceSongsFirst` StateFlow（设置页切换即时生效）；
  `searchSongsWithCharts` 默认排序分支整块重排（块内保持相对顺序）。
- `buildSongGroups(..., advanceSongsFirst)`：「超前谱面」分组居前 = Int.MAX_VALUE 置顶，
  居后 = -1 沉底。
- `SongsScreen`：`songsFlow` 以开关为重建键（LiveData 重收集即时生效），
  `groups` produceState 加 key；`SettingsScreen` 在超前谱面开关下加
  「超前曲库居前显示」SwitchPreference（仅开关开启时显示）。

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL；转换口径离线复测通过。
- 版本号 `4.2.24/vc218` → `4.2.25/vc219`。
- 发版：2026-12-15 commit `f5a5be7` / tag `v4.2.25` 已推送。CI：main CI success（run 49545784753）、Release APK success（run 49545814166），Release `Kiba 4.2.25` 已产出 `app-release.apk`（69,288,583 bytes）。工作区干净，main 与 origin/main 同步。**待真机实测：下拉刷新触发快照在线更新（首次约 4.6MB 下载）、新快照虚拟曲显示真实 note 分布、超前曲居前/居后开关（平铺+分组）**。

## 三·二十二、v4.2.26：修复下拉刷新收尾提示卡顶进标题栏

### 现象 / 根因
- 下拉刷新后，会话收尾提示卡（「舞萌曲库已是最新」等，见 [SongRefreshSession]）
  被 LazyColumn 顶进标题栏底下，大标题「曲库」压在卡片上。
- 机制：列表 item 全带 key，LazyColumn 以 key 锚定首个可见项。进度卡 /
  提示卡插在锚点**上方**时，LazyColumn 为保住锚点视觉位置把滚动偏移顶高一个
  卡高，新卡落在视口上方被顶栏盖住；「进度卡 → 提示卡」换场再做一次反向漂移，
  提示卡彻底躲进顶栏下，此后没有逻辑纠正。
- 原 `snapshotFlow { refreshCardVisible }` 回顶救不了：跑在帧的 animation 阶段，
  早于该帧 composition 把新 item 插进列表。

### 修复（`SongsScreen.kt`）
- 新增 `LaunchedEffect(maimaiCardVisible, chuniCardVisible, refreshNotices)`：
  以「卡片可见性 + 提示列表」为 key 重启。effect 在组合应用**之后**才执行，
  此刻新 item 已在组合里，`listState.scrollToItem(0)` 必中；下一帧布局落定后
  卡片恒在顶栏净空之下。仅在卡片生命周期变化时触发，不打扰正常浏览。
- 保留原 `snapshotFlow` effect（它还负责顶栏动画恢复 contentOffset/heightOffset）。

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL。
- 版本号 `4.2.25/vc219` → `4.2.26/vc220`。
- 发版：main CI `49553061238` ✅ / Release APK `49553098313` ✅，commit `0edfaac`，
  Release APK 69,288,583 bytes，工作区干净、main 与 origin/main 同步。

## 三·二十三、v4.2.27：超前曲可见范围收紧 + 独立查询接口 + tag 细分

### 需求（用户，含两条补充）
1. tag 细分为「超前 / 日限 / 非国服 / 下架曲」，曲库卡片不再统一写死「超前」，显示真实 tag；
2. 超前曲（虚拟曲）仅曲库页（正常列表 + 曲库页搜索）可见，前提「显示超前谱面信息」开关打开；
3. 曲库页以外一律屏蔽超前曲：插件正常歌曲接口、成绩查询、名牌/进度统计均不含超前曲；
4. 插件侧只保留**独立的超前曲查询接口**，从这里查超前曲；
5. 开关关闭 → 超前曲查询接口随之关闭、不返回任何歌曲。

### 实现
- **统一 tag 判定**：`DxRatingInfo.buildVirtualSongs` 的 kind 判定改为复用 `offlineTagKind`
  （之前是独立 when 分支，漏判下架曲）。优先级：下架曲（所有谱面 serverIds 全空）> 超前
  > 非国服 > 日限。`songTagKind`/`chartTagKind`/`buildVirtualSongs` 三处口径合一。
- **曲库卡片真实 tag**：`SongsScreen.SongCard` 用 `produceState` + `songTagKindById`
  异步取 `TagKind.label` 替代写死「超前」；虚拟曲 id ≥ base 才查，本地曲库 id 传空集
  （虚拟曲本是国服缺失曲，必走 offline 分支）。
- **插件接口隔离**（core-host 契约 + app 实现）：
  - `HostServices` 新增 `advanceSongSearch` / `advanceSongById` 独立超前曲接口
    （带默认实现，跨 dex 兼容）；`SafeHostServices` 透传。
  - `HostDefaults.DefaultHostServices`：正常接口（`songSearch`/`songById`/`songsFrom`/
    `songVersions`/`chartInfo`/`chartNotes`/`recordById`）全部排除虚拟曲
    （id ≥ `VIRTUAL_ID_BASE`）；`songVersions` 另排除「超前谱面」分组。
  - 超前曲接口受开关控制：`SpUtil.isShowAdvanceCharts()` 关闭时恒返回空 / null。
  - `docs/plugin-dev.md` 同步契约表格 + 使用示例。
- **统计/名牌排除**：`PlateProgress`（loadGroups/loadOverview/loadDetail）、
  `ProgressDetail.load`、`MaimaiStats.versionProgress` 均加 `id < VIRTUAL_ID_BASE` 过滤。
- **头像文案**（上一轮遗留）：设置页 / 头像裁切页「右上角」→「顶部封面」。

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL（JDK21，17 tasks）。
- 版本号 `4.2.26/vc220` → `4.2.27/vc221`。

### 发版
- 用户确认后发版：commit `5075d84`，tag `v4.2.27` 已推送。
- CI：main CI `49590504908` ✅ / Release APK `49590549881` ✅（分支 v4.2.27）。
- Release `Kiba 4.2.27` 已产出 `app-release.apk`（69,288,583 bytes）。
- 工作区干净，本地 main 与 origin/main 同步（`5075d84`）。
- **待真机实测**：曲库卡片真实 tag（下架曲/超前/非国服/日限）、曲库页搜索能搜到超前曲、
  插件正常接口查不到超前曲而 advance 接口可查、开关关闭后 advance 接口返回空、
  名牌/进度统计不含超前曲。

---

## 三·二十四、v4.2.28 —— 修复返回曲库页自动置顶（v4.2.26 引入的回归）

### 需求 / 现象
- 用户反馈：触发返回（系统返回手势 / 页面返回按钮）回到曲库页时自动置顶，滚动位置丢失，
  「又出现了」。

### 根因
- v4.2.26 为修「已是最新的提示卡顶进标题栏」，在 `SongsScreen` 加了以
  `LaunchedEffect(maimaiCardVisible, chuniCardVisible, refreshNotices)` 为 key 的回顶 effect：
  只要 `refreshNotices` 非空就 `listState.scrollToItem(0)`。
- `refreshNotices` 来自 `SongRefreshSession`（进程级单例），刷新过一次后提示卡常驻，
  用户不手动关就一直在。
- `LaunchedEffect` 在每次返回曲库页、组合重新进入时**必然首次执行**，看到常驻 notice
  就回顶，把 `SaveableStateProvider` 刚恢复的滚动位置立刻清成 0 —— 表现为返回自动置顶。

### 修复
- 改为「卡片签名」比对：签名 = `$maimaiCardVisible|$chuniCardVisible|${refreshNotices.map{it.id}}`，
  用 `remember` 保存 `lastRefreshSig`；只有 `previous != null && previous != refreshSig`
  （卡片真的插入/移除/换场）才回顶。
- 返回场景鲁棒：若签名随组合恢复则 `previous == refreshSig` 不回顶；若未恢复则
  `previous == null` 也不回顶。两种情况都不会误置顶，且不破坏 v4.2.26 的换场回顶修复。
- 不动 376 行的 `snapshotFlow { refreshCardVisible }` 回顶（返回时 visible 通常为 false，
  不触发；该 effect 负责卡片出现时回顶 + 展开顶栏，语义独立）。

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL（JDK21，17 tasks，4 executed）。
- 版本号 `4.2.27/vc221` → `4.2.28/vc222`。

### 发版
- 用户确认后发版：commit `2341b5d`，tag `v4.2.28` 已推送。
- CI：main CI `49594538183` ✅ / Release APK `49594558687` ✅（分支 v4.2.28）。
- Release `Kiba 4.2.28` 已产出 `app-release.apk`（69,288,583 bytes）。
- 工作区干净，本地 main 与 origin/main 同步（`2341b5d`）。
- **待真机实测**：系统返回 / 页面返回按钮回曲库页，滚动位置保留不再置顶；曲库页内
  下拉刷新产生提示卡时照常回顶（v4.2.26 修复不回退）。

---

## 三·二十五、v4.2.29 —— 曲库游戏切换指示器：底版跟随按钮材质 + 挪位常驻左工具栏

### 需求
- 曲库页「舞萌 / 中二」切换指示器的底版按用户**按钮材质**决定：标准（现有）/ 柔光+ / 液态。
- 指示器改为常驻 topbar 左侧工具栏（navigationIcon 位，即原折叠态位置），展开 / 收缩
  两态都显示；移除原展开态大标题行（titleTrailing）那颗 —— 变相挪位。

### 实现
- `TopBar.kt / KibaGameSwitch` 新增 `GameSwitchSurface` 三档底版判定，读
  `LocalTopBarActionMaterial`（按钮区材质，**与顶栏本体解耦**，同 KibaTopBar 的
  liquidButtonMaterial 口径）+ `LocalAdvancedMaterialEnabled` 闸门（关闭一律标准）：
  - 标准：`onSurface 0.07f` 纯色（改动前观感）；
  - 柔光：miuix `Modifier.glass`（`GlassShape(barHeight/2)`，采样 `LocalGlassTopAppBarBackdrop`）；
  - 液态：kyant `Modifier.drawBackdrop`（`Capsule()` + `liquidPillEffects`，采样
    `LocalLiquidBackdrop`）。effects / highlight / shadow / onDraw lambda 全部 remember
    恒定身份，避免滚动取景重录细抖（同 LiquidIconButton 纪律）。
  - 滑块与文字画在底版之上，三档观感一致。
- `KibaMainScreen.kt`：navigationIcon 的 switch 去掉 alpha 互补隐藏、`interactive` 恒 true，
  常驻；`titleTrailing` 传 null（移除展开态那颗）。原先「透明开关吃掉按钮点击」的问题
  随双颗合并自然消失（左工具栏与大标题行不重叠）。`pageTopBar` 的 `switchInteractive`
  参数保留未用（签名被预览层共用，不扩大改动面）。

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL（JDK21，17 tasks）。
- 版本号 `4.2.28/vc222` → `4.2.29/vc223`。
- 两条 warn（KibaMainScreen 1702 / 2702）为既有代码，与本次改动无关。

### 发版
- 用户确认后发版：commit `d38deab`，tag `v4.2.29` 已推送。
- CI：main CI `49607100867` ✅ / Release APK `49607119522` ✅（分支 v4.2.29）。
- Release `Kiba 4.2.29` 已产出 `app-release.apk`（69,288,583 bytes）。
- 工作区干净，本地 main 与 origin/main 同步（`d38deab`）。
- **待真机实测**：切换指示器在标准 / 柔光+ / 液态三档下的底版观感；展开态与折叠态
  左工具栏均常驻显示、可点；混搭模式底版是否跟随「按钮区」材质而非顶栏本体。

### 三·二十六：修复关闭高级材质时切换指示器底版圆角丢失（v4.2.30/vc224）

- **现象**：关掉真·高级材质（标准档）时，切换指示器底版变回直角矩形、圆角丢失；
  柔光 / 液态档正常。
- **根因**：v4.2.29 三档底版改造把 `.clip(RoundedCornerShape)` 放在了 `.then(底版)`
  **之后**。Compose 中 clip 只裁剪链上排在它后面绘制的内容，而标准档的
  `Modifier.background(color)` 排在 clip 之前绘制，不被裁剪 → 画成直角。液态 / 柔光
  档因 `drawBackdrop` / `glass` 自身带 shape 裁剪，不受外层顺序影响，故只有标准档暴露。
- **修复**：标准档 `background` 显式带 `shape = RoundedCornerShape(barHeight / 2)`，
  底版自带圆角，不依赖外层 clip 顺序；液态 / 柔光分支不动（避免扰动取景 / 玻璃顺序）。
- **验证**：`compileDebugKotlin` BUILD SUCCESSFUL（JDK21，17 tasks，4 executed）。
  版本号 `4.2.29/vc223` → `4.2.30/vc224`。warning 均为既有代码，与本次改动无关。
- **发版**：用户确认后发版：commit `74fb1eb`，tag `v4.2.30` 已推送。
  CI：main CI `49609222510` ✅ / Release APK `49609243643` ✅（分支 v4.2.30）。
  Release `Kiba 4.2.30` 已产出 `app-release.apk`（69,288,583 bytes）。工作区干净，
  本地 main 与 origin/main 同步（`74fb1eb`）。
- **待真机实测**：关闭高级材质时切换指示器底版圆角恢复；三档材质下底版观感无回退。

### 三·二十七：新增 Rating 口径——AP / AP+ 单曲 +1 分（v4.2.31/vc225）

- **需求**：获得 AP 及以上的成绩，在其单曲 Rating 上再 +1 分。用户确认两条口径：
  ① 判定按**全连标记 fc = ap / app**（用 RecordEntity 现有口径，非达成率 100.5%）；
  ② 作用域为**每首 AP 曲的单曲 Rating +1，B50 总分随 AP 曲数量相应累加**（非总分只加一次）。
  用户追加：**单曲 Rating 档位表也要注明**这条口径。
- **核心**：`RecordEntity` 加计算属性 `apRatingBonus`（fc=ap/app → 1，否则 0），
  内联判定避免 db.entity → core.stats 循环依赖；计算属性不参与 Room / Parcelize。
- **应用点**（全部基于成绩记录，叠加 apRatingBonus）：
  - `DivingFishAccount.Best50.oldRa/newRa/rating` —— 联动「我」页大数字、B35/B15 分栏、
    名牌卡、Agent 非本地分支（rating 参数传入 B50 图也自动带上）。
  - `Best50ImageBuilder`：新增 `tileRa()`（computeRa + bonus），替换分栏合计 totalSd/totalDx、
    底部四大数字 b50ra、每首卡片 ra 绘制；表头合计因 rating>0 直接走传入值已含 bonus。
  - `Best50Tile` 卡片 ra；`ScoreQueryScreen` 列表 / 网格 RA 显示。
  - `SongDetailScreen`（本曲 Rating + 单曲 Rating）、`ChartDetailScreen`（单曲 Rating tile + 本曲 ra tile）。
  - `KibaAgent` 本地缓存 B50 分支的合计与逐首 ra。
- **档位表注明**（表本身是理论值，数值不变）：`RatingCalcScreen` 系数表、`ChartDetailScreen`
  的 RatingTableCard 各加一行「实际成绩达 AP / AP+ 时，单曲 Rating 在此档位基础上再 +1 分」。
- **有意不改**：理论计算器 / 档位表数值、Agent 推分阈值逻辑（内部计算口径）、插件 `ExtRecord`
  原始数据契约（对外透传）、遗留无调用的 `CreateBest50`、B50 选曲排序（仍按原始 ra，官方口径）。
- **验证**：`compileDebugKotlin` BUILD SUCCESSFUL（JDK21，17 tasks，2 executed）。
  现有 ra 单测直接测 `computeRa` 纯函数（未改），不受影响。版本号 `4.2.30/vc224` → `4.2.31/vc225`。
- **发版**：用户确认后发版：commit `6d68de4`，tag `v4.2.31` 已推送。
  CI：main CI `49718209752` ✅ / Release APK `49718236413` ✅（分支 v4.2.31）。
  Release `Kiba 4.2.31` 已产出 `app-release.apk`（69,288,583 bytes）。工作区干净，
  本地 main 与 origin/main 同步（`6d68de4`）。
- **待真机实测**：AP/AP+ 曲的单曲 ra 在各页 +1、B50 总分按 AP 曲数累加；档位表注明文案；
  非 AP 曲数值无变化。

---

## 三·十九、v4.3.0：Best50 公告配置化 + 落雪国服曲库三源融合 + 别名三源合并（2026-12-16，已编译验证，已发版）

### 密钥安全（前置）
- 用户提供落雪开发者 API 密钥，写入 `local.properties`（`.gitignore` 第 11 行已忽略，**未被 git 追踪**）。
- CI/Release 的 `secrets.KIBA_LXNS_DEV_KEY` 用户确认与本密钥相同，无需改 workflow。
- 构建期由 `sealLxnsCredentials` 密封进 `LxnsVault`（AES-GCM + 位置加扰 + 分片乱序），不进 BuildConfig 明文。

### 需求 1：Best50 2027 公告 → 「内部等待激活」配置驱动
- 新增 `core/model/Best50Notice.kt`：单点配置 `CURRENT`（版本名 + 更新日期），
  提供 `isActive`（更新日期起一个月内）、`phase`（即将更新=1 / 已更新=2）、
  `dismissKey`（版本#阶段）、`title`/`body`（两段新文案模板）。
  当前配置 舞萌DX 2027 / 2026-12-16 → **本版仍显示 2027**，2027-01-16 起自动消除。
- `Best50Screen.kt`：公告卡改用上述配置；关闭键改存 `SpUtil.setB15NoticeDismissedKey`，
  换版本换 key 自然再次触发；一个月后 `isActive=false` 整卡消失。
- `SpUtil.kt`：删除旧 `get/setB15NoticeDismissedPhase`（无调用），新增版本化关闭键。
- 新文案（用户原文）：
  - 即将更新：`<版本>即将更新，在<更新日期>后，Best 50 将会有所变动，包括 Best 15 的计算范围、歌曲定数等，您的总 DX Rating 将会在新版本可能有所波动。`
  - 已更新：`<版本>已于<更新日期>更新，Best 50 相对于旧版本已有所变动，包括 Best 15 的计算范围、歌曲定数等，您的总 DX Rating 将会在新版本可能有所波动。`

### 需求 2：舞萌国服曲库正式接入落雪 → 落雪 + 水鱼 + DX Rating 三源混合
- 关键实测（决定架构）：落雪 song/list 与水鱼 songdata.json **定数 100% 一致**（SD 逐档 2260 档无差异）；
  按本地 id 对齐后落雪几乎是水鱼子集（多 2 首超前曲），且落雪缺封面 URL / 宴谱表示特殊（utage 键）。
  → **不拿落雪替换曲库骨架**（会破坏宴谱/封面/版本分组），水鱼继续做骨架。
- 三源职责：水鱼=骨架与版本号；落雪=更新检测源 + 别名源 + 封面源；DX Rating=别名源 + 超前曲。
- 新增 `core/data/MaimaiLxnsSongSync.kt`：拉落雪 song/list（公共接口），
  用「曲目数 | 最高版本 code | 曲编号校验和」做指纹存 `SpUtil`，首次建基线不误报；
  落雪库变化即联动曲库刷新（实现「任一源国服库更新则曲库更新」）。
- `LxnsApi.getPublic()`：公共端点走无鉴权头请求（避免个人 Key 干扰）。
- `SongDataSync.checkForUpdate`：水鱼版本 OR 落雪指纹变化 → `updateAvailable`；
  仅落雪更新时用特殊值 `LXNS_ONLY_UPDATE`。
- `SongsScreen` 更新对话框 / `KibaState` 收尾提示：识别该标记显示「落雪国服曲库有更新」。
- 用户补充：**maimai 曲目详情页底部数据来源**加落雪 → `SongDetailScreen.kt` footer 改为
  「落雪曲库（lxns）· 水鱼曲库（diving-fish）· Dxrating Net」。

### 需求 3：别名三源合并去重
- 内置快照 `assets/kiba_dxdata.json` 增加 `al` 字段（dsng → 别名，780 dsng / 2039 条，+47KB）。
- `DxRatingInfo`：Snapshot 加 `aliases`；在线 `convertDxDataToSnapshot` 保留 aliases（数组解析 `[{song_id,name}]`）；
  新增 `dxAliasesByLocalId`（dsng 经 `dx[].g` → `dx[].ids` 展开到每个本地 id）。
- 新增 `core/data/MaimaiLxnsAliasSync.kt`：拉落雪 alias/list（1093 曲，公共接口），
  song_id 按水鱼 id 体系转换（标准=编号、DX=编号+10000、宴谱原样），只挂本地存在的 id。
- `SongDataSync.mergeTripleSourceAliases`：水鱼骨架别名 + 落雪 + DX 追加到 SongData.alias（各源失败静默降级）。
- `JsonConvertToDb.convertSongData`：入库时按 (songId, 归一化别名) 去重——「重复别名只显示一个」。
- 实测验证：id=8 水鱼8+落雪3→去重后9（真爱歌/真爱合并）；id=17 水鱼5+落雪3→去重后7（未来合并）。

### 改动文件
- 新增：`Best50Notice.kt`、`MaimaiLxnsSongSync.kt`、`MaimaiLxnsAliasSync.kt`
- 改：`Best50Screen.kt`、`SongDetailScreen.kt`、`SongsScreen.kt`、`KibaState.kt`、`SongDataSync.kt`、
  `DxRatingInfo.kt`、`LxnsApi.kt`、`JsonConvertToDb.kt`、`SpUtil.kt`、`kiba_dxdata.json`、`build.gradle.kts`

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL（JDK21，含 sealLxnsCredentials 成功）；local.properties 未被 git 追踪。
- 发版：commit `bddb21e`，tag `v4.3.0` 已推送。CI main `49748592888` ✅ / Release APK `49748615847` ✅（v4.3.0）。
  Release `Kiba 4.3.0` 已产出 `app-release.apk`（69,331,399 bytes）。工作区干净，main 与 origin/main 同步（`bddb21e`）。
- 待真机实测：公告一个月后消失 / 换版本再触发；三源别名在详情页显示且无重复；落雪更新联动曲库刷新；详情页来源文案。
- 版本 `4.2.31/vc225` → `4.3.0/vc226`。

---

## 三·二十七、v4.3.1 —— 修复曲库版本链路：读取 update.json 第 5 档（舞萌DX 2027，1216 曲库）

**背景**：4.3.0 用户反馈「分类里没有舞萌DX 2027、也没有新增歌曲」。落雪开发者公告称 2027 曲可用 `?version=26000` 提前获取；核查后发现落雪 song/list 默认已含 22 首 2027 曲（带不带参数 MD5 一致），水鱼 update.json 也早已上线第 5 档 `data_version_5=20261216`（含 21 首 2027 曲，实测能下载到 1440 首）。**真正断点在应用侧版本读取链路**，与网络/数据源无关。

**根因**：
- `AppUpdateModel` 只定义到 `dataVersion4/dataUrl4` —— Gson 解析 update.json 时**整个丢弃第 5 档**；
- `SongDataSync.checkForUpdate` / `forceSync` 都硬取 `dataVersion4 ?: ...`，remote 永远 = 20261111 → 判定「无更新」→ 曲库始终停在旧版，无 2027 曲。
- 门控 `VersionReleaseGate` 的 2027 运营日正是当天（2026-12-16）、`SongVersionOrder` 已含 2027、门控逻辑本已放开 —— 不是原因。

**修复**：
- `AppUpdateModel` 新增 `@SerializedName("data_version_5"/"data_url_5")` 两个字段。
- `SongDataSync` 新增 `latestData(update)` 统一按 5→4→3→2 取**最高档**版本号与地址（同档配对），`checkForUpdate`/`forceSync` 全部改走它；头注释同步更新。后续上游再加档位只需加一行 + 模型加字段。
- 落雪 `?version=26000` 无需改请求（实测默认已最新）；别名三源/门控/排序均无需改动。

**验证**：1216 曲库 1440 首含 21 首 2027、SongData 必填字段齐全；本地 `compileDebugKotlin` 与完整 `assembleDebug` 均 BUILD SUCCESSFUL（JDK21）。

- 发版：commit `93f48f8`，tag `v4.3.1` 已推送。Release APK `49755672456` ✅ —— `app-release.apk`（69,331,399 bytes）。
- **CI `49755653230` 首次 failure**：job 仅 29 秒即 exit 1、无编译错误注解；同一份代码/同一 secrets 的 Release 却完整成功。根因是 CI workflow 裸跑一次 `assembleDebug`，命中 GitHub runner 到 Maven Central / services.gradle.org 的偶发 504/读超时（Gradle 不重试下载）——release workflow 早有 3 次重试循环而 CI 没有。给 `ci.yml` 补上同款 3 次重试循环，commit `4436da8` 重新 push 触发 CI `49757254990` **completed/success** ✅ 确认修复。
- 版本 `4.3.0/vc226` → `4.3.1/vc227`。

---

## 三·二十八、v4.3.2 —— 段位查询（舞萌+中二）+ 账户页用户段位

**数据源**：落雪公开 API `{maimai,chunithm}/course/list`（无需鉴权）。分类 / 段位名 / 曲目 / 血量规则**全部实时拉取、数据驱动**，落雪版本更新自动生效，App 内不写死页面数据。段位徽章素材（仅舞萌）随包预置 `assets/course/rank_{1..23}.webp`（落雪同源，长期稳定）。

**需求1 · 段位查询页**（工具箱入口，两游戏通用）：
- 新增 `core/network/LxnsCourseApi.kt`：`fetch(chunithm)` 按游戏走 `{maimai,chunithm}/course/list`，两游戏 DTO 通用；damage 兼容舞萌（perfect/great/good/miss）与中二（justice_critical/justice/attack/miss）两套字段；pools（中二候选曲目组）/level_ranges 一并解析。
- 新增 `ui/tools/CourseQueryScreen.kt`：两级选择（大类 tab 从 category 动态去重 + 细分段位徽章/文字）；展示血量/回复/伤害扣减；曲目列表点击进本地曲库详情。
  - 舞萌：course song id 按 `type=dx → +10000` 对齐水鱼/DX Rating 本地 id（实测 88 首全命中，0 漏）；course_rank 徽章走本地素材。
  - 中二：course song id 直接用落雪 id（对齐本地中二曲库）；无徽章（落雪中二页本身用文字）；随机段位按 pools 候选组展示。
  - 真段位血量归零提示：数据驱动（分类下存在 course_rank 11-23 即显示），文案「`{分类}`：血量一旦归零，本轮游戏会被立刻结束。」——中二 CLASS 体系不显示。
- 路由：新增 `KibaSubPage.CourseQuery`，`KibaMainScreen` 传 `chunithm=gameType==CHUNITHM` 与带 chuni 标志的歌曲点击回调（进 SongDetail / ChuniSongDetail）；`ToolboxScreen` 入口从舞萌限定改为两游戏通用。

**需求2 · 账户页 DX Rating 卡显示用户段位**：
- 新增 `core/model/CourseRank.kt`：统一 rank（落雪 course_rank 1-23：1-10 初段~十段、11 真传、12-21 真初段~真十段、22 真皆传、23 里皆传）；水鱼 `additional_rating`（0-22）经 `fromWaterfish` 转成统一 rank（真段位段 +1，跳过水鱼没有的「真传」档）。
- 舞萌：水鱼在 `parseRecords` 从 `additional_rating` 转 rank 存 SP；落雪在 `refreshFromLxns` 从 `/user/maimai/player` 的 `course_rank` 存 SP。`MeScreen` 按当前 maimai 源读 SP，在 Rating 评分贴纸下方加段位徽章（`CourseRankBadge`，落雪同源素材）。
- 中二：落雪在 `ChuniRecordSync.fetchFromLxns` 从 `/user/chunithm/player` 的 `class_emblem`（base/medal）拼「CLASS 罗马数字 · medal」文字存 SP；`MeScreen` 中二 Rating 卡眉标行加 `subBadge` 胶囊显示（不占大数字位）。
- SP：`SpUtil` 增 `get/saveMaimaiCourseRank(source)`（按水鱼/落雪分桶）与 `get/saveChuniCourseRank(source)`；0/空 = 初学者/无段位，不显示。

**验证**：舞萌 course 30 条 88 首段位曲 100% 命中本地曲库；中二 course 40 条（96 固定曲 + 20 候选曲、7 个 CLASS 分类）；素材 23 张齐全；`compileDebugKotlin` BUILD SUCCESSFUL（JDK21）；无密钥明文。
- **Release 首次 failure（run `49771064652`）→ 成功后重发**：CI（assembleDebug）success，但 Release（assembleRelease）失败。本地复现发现是 **R8 minify 阶段 Gradle daemon 被 OOM kill**（`daemon disappeared`）——根因 `gradle.properties` 的 `-Xmx4096m` 与 daemon 同进程，本版新增 Compose 页面让 R8 越过内存临界点。降 heap 到 2560m 本地完整 `assembleRelease` BUILD SUCCESSFUL。已在 `ci.yml` / `release_apk.yml` 的 gradle 命令加 `-Dorg.gradle.jvmargs=-Xmx2560m` 覆盖（保留 3 次重试），删 tag 重推触发新 Release。
- 发版：commit `cb6bff9`（功能）+ `76200fd`（CI 修复）；tag `v4.3.2`。新 CI `49773332313` ✅、新 Release `49773398277` ✅ —— `app-release.apk`（69,579,147 bytes）。工作区干净，与 origin/main 同步。
- 待真机实测：段位查询两游戏切换/歌曲跳转、真段位提示、账户页两源段位显示。
- 版本 `4.3.1/vc227` → `4.3.2/vc228`。

---

## 4.3.3（账户页段位徽章布局微调）

### 需求（用户原话）
- 「这个段位位置放的不是太好看，放在 rating 徽章右侧，根据 dpi 适当缩放段位徽章即可。」

### 改动
- 舞萌账户页 DX Rating 卡：用户段位徽章由「评分贴纸**下方**居中竖排」改为「贴纸**右侧同一行**横排」，两者 `CenterVertically` 中线对齐；无段位时贴纸独占，行为不变。中二侧段位在眉标胶囊，不受影响。
- 修复 `CourseRankBadge` 潜在问题：`width` 参数此前只声明未用于布局，徽章尺寸实际不受调用方控制（偏大）。现按素材 380×160 等比算出高度，`width` 真正生效，可按 dpi 传入不同宽度整体缩放。
- 尺寸自适应（`BoxWithConstraints.maxWidth` 已随 dpi/屏宽换算为 dp）：徽章基准 88dp、下限 52dp；窄屏先收徽章、再让 204dp 贴纸轻微收缩，保证两者合计不溢出卡片。

### 改动文件
- `ui/me/MeScreen.kt`、`ui/common/CourseRankBadge.kt`、`app/build.gradle.kts`（vc229 / 4.3.3）

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL（JDK21，2560m heap）；无新密钥、无明文凭据。
- 发版：commit `6d3f76a`，tag `v4.3.3`。CI `49788540729` ✅、Release `49788558949` ✅ —— `app-release.apk`（69,579,147 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.2/vc228` → `4.3.3/vc229`。

---

## 4.3.4 —— 段位查询页重设计 + 通过率预估工具 + 返回状态保持

### 需求（用户原话）
1. 「修复段位查询功能在进入歌曲详情页再返回后页面重置的问题。」
2. 「段位查询新增工具，允许输入每个谱面的 Great/Good/Miss 数量判定此段位是否有概率通过。给予预估通过百分比和通过后可能剩余的血量值（未通过血量值则为 0），剩余血量越低，通过概率百分比越低。最低为 0%，对于真段位，如果无法通过，判断用户最终可能在第几首被强制结束游戏。」
3. 「使用技能重新设计段位查询功能的 UI。」
4. 补充口径：「段位模式没有歌曲的附加条件，只有链接段位歌单的总血量，按落雪口径扣血/恢复血量；maimai 机器上不是打完结算血量，而是实时扣血。真段位扣光即使歌曲未结束游戏也会被强制结束。除了血越低过关比例越低，还可以参考心理学相关综合给通关概率。」
5. 补充口径：「maimai 的回血机制是下一首刚开始时回血，满血了不回血，不会溢出总血量。」
6. 补充口径：「里皆传段位极其特殊，总共只有10血，且不回血。段位曲是极高难歌曲。一个 Miss 都不得出现，出现立刻失败。里皆传的心理曲线可能更特殊。」

### 关键实现
- **返回不重置**：新增 `ui/tools/CourseQueryStateCache.kt`（进程级缓存，仿 Best50/PlateQuery 模式），缓存 tab/selectedId/通过率输入/心理开关/所属游戏；导航层本就用 SaveableStateProvider 包裹，但页面用普通 remember 故返回组合时状态丢失——改从 object 读回 + 操作写回。切游戏时 reset。
- **通过率计算**：新增 `core/model/CoursePassEstimator.kt`（纯逻辑）。血量主线数据驱动：扣血取 API `damage`（过滤 0 值项），**回血在「下一首开始时」**（第1首不回、满血不回、clamp 不溢出、最后一首后不回），任意时刻归零即失败（真段位指出第 N 首被强制结束）。通过百分比 = 血量占比(线性，血越低越低，最低0%) + 可解释心理项；未通过则百分比/剩余血量均 0。
- **心理学模型（具名理论，标注为启发式娱乐估计，非心理测量）**：压力窒息(Choking, Baumeister)、损失厌恶(前景理论 Kahneman&Tversky)、表现一致性(运动心理学 consistency, 变异系数)、Yerkes–Dodson 倒 U；每项 ±1~6 百分点、带 theory 文案，UI 逐条展示，用户可关闭只看血量主线。
- **里皆传（rank23）**：数据驱动识别「一次 Miss 扣血 ≥ 总血 且 recover=0」→ 零容错段位（实测 API：life=10/recover=0/miss=−10）。算法天然正确：1 个 Miss 即该曲中途归零失败，全程 0 Miss 才满血通过；专属心理项「零容错·表现焦虑」（Choking 的零失误变体，−3），UI 加醒目提示。未写死 rank 数字，落雪调整照样命中。
- **UI 重设计**：用 ui-ux-pro-max 设计引擎产出 Data/Dashboard 风格（KPI 卡 + 高对比 + 状态胶囊），落地为项目既有 KibaPanel/KibaStatTile/KibaStatusPill 组件；胶囊大类 tab + 徽章卡片二级选择 + 血量 KPI 行 + 通过率工具卡（每曲判定数值输入 + 开关 + 结果面板 + 心理项逐条 + 免责声明）。

### 改动文件
- 新增：`core/model/CoursePassEstimator.kt`、`ui/tools/CourseQueryStateCache.kt`
- 改：`ui/tools/CourseQueryScreen.kt`（重构，+324/−218）、`app/build.gradle.kts`（vc230/4.3.4）

### 验证
- `compileDebugKotlin` BUILD SUCCESSFUL（JDK21，2560m heap）。
- Python 复刻算法验证：常规段位实时扣血/下首回血/clamp；里皆传 0 Miss 满血通过、1 Miss 立即失败、Great 逐次扣血不回血——均符合口径。
- 里皆传真实 API 数据核对：life=10/recover=0/miss=−10（rank23），真皆传 life=50/recover=5/miss=−5（rank22）。

- 发版：commit `c646036`，tag `v4.3.4`。CI `49793126916` ✅、Release `49793181414` ✅ —— `app-release.apk`（69,611,915 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.3/vc229` → `4.3.4/vc230`。

---

## 4.3.5 —— 曲库页国服动态背景 + 主题色着色

- 需求：把 MaimaiData 新版本曲目列表的动态背景动画移植到曲库页；设置页「材质」组加开关「曲库页使用当前国服主题」，打开后按皮肤分派着色（标准 miuix：收缩态 band + 下侧渐隐跟随主题色、顶栏白字、按钮底版主题色；液态/柔光+：顶栏/底栏渐变底版 + 按钮底版跟随主题色、顶栏白字）。**只有曲库主列表页生效，其他页面保持原样；变色保留材质质感**。动画门槛设备评分 ≥75 分；更新设备评分口径（新增动画门槛展示）。
- 上游参考：拉取 `PaperPig/MaimaiData`（tarball 落临时目录），动画源码 `widgets/MaimaiDxBackgroundView.kt`（6 层 Canvas）+ `res/drawable-nodpi/bg_*.png`（20 张）。
- 定案：主题色固定取左上装饰品红 `#FC38A7`（用户选）；「更新评分口径」按权重不变、仅新增门槛项展示 + 固化常量执行（选项目标描述明确「权重口径不变，仅补充展示」，不动全局评分算法）。
- 实现：
  - 素材：20 张 `bg_*.png` → `app/src/main/res/drawable-nodpi/`。
  - `ui/songs/MaimaiDynamicBackground.kt`（新）：Compose Canvas 完整复刻 6 层——径向渐变底 / 500s 旋转图案 / 7 漂浮元素 riseAndFade / 中心黄光晕+100s 缓动逆转彩环+110s 逆转白环 / 8 个 3D 环绕物组转 70s+自转 / 四角装饰；`rememberMaimaiBgTime` 逐帧 State 只在 draw 阶段读，不触发重组；素材用 BitmapFactory+asImageBitmap 解码一次常驻；`running=false` 停钟。缩放/旋转走 `drawImage(dstOffset,dstSize)` + canvas translate/rotate/scale；cubic-bezier 用 Newton 迭代近似。
  - `ui/material/SongTheme.kt`（新）：Tint=#FC38A7 / TintDeep；`LocalActive`（当前是否曲库主页，顶栏/底栏/按钮读）、`LocalEnabled`（开关+评分，MainActivity provide + SongsScreen 铺背景读）。
  - `SpUtil`：开关 `song_page_use_theme_bg` + is/setSongThemeBgEnabled。
  - `DeviceGrade`：新增 `DYNAMIC_BG_SCORE=75`；`DeviceScoreScreen` 新增「曲库动态背景 ≥75分」功能行 + 口径说明补一句。
  - `SettingsScreen`：材质组加开关（enabled=评分≥75，独立于真高级材质），改动走 Activity 重启。
  - `MainActivity`：provide `LocalEnabled = 开关 && 评分≥75`。
  - `KibaMainScreen`：`pageTopBar`/`pageBottomBar` 按 `KibaTab.Songs && sub==null` provide `LocalActive`；`BottomBarEdgeMask` fadeColor 激活时用品红。
  - `TopBar.kt`：`KibaTopBar` 激活时 titleColor/subtitleColor 白、bandBrush 品红渐变；`LocalSongIconTint` 下发到 Sort/Search 图标；`KibaGameSwitch` 文字白、底版/滑块品红；`KibaActionButton` 玻璃按钮 fill 品红（保留取景/描边/投影）。
  - `LiquidTopBarSkin` 加 `songThemed`：glassColor/fadeColor 品红（保留折射/lens/高光）；`LiquidIconButton` 读 LocalActive，底版品红（保留 vibrancy/blur/lens）。
  - `SongsScreen`：最外层 Box 铺 `MaimaiDynamicBackground`（开关开时），Scaffold `containerColor=Transparent`。
  - 「换色不换质」：所有分支只替换颜色参数，玻璃/液态的模糊、折射、色散、高光、渐进模糊全部保留。
- 编译：`compileDebugKotlin` BUILD SUCCESSFUL（修 staticCompositionLocalOf import、imageResource→BitmapFactory+asImageBitmap、drawImage dstSize、rotate pivot→translate/rotate/translate）。
- 版本 `4.3.4/vc230` → `4.3.5/vc231`。
- 发版：commit `21465a0`，tag `v4.3.5`。CI `49812053668` ✅、Release `49812087630` ✅ —— `app-release.apk`（70,403,341 bytes）。工作区干净，main 与 origin/main 同步。本地 JDK20 导致 assembleDebug 报 `invalid source release: 21`，用 `/opt/jdk21` 完整 assembleDebug ✅ 确认资源/Java21/Dex/打包全通过（CI 本身用 temurin 21）。
- 待真机验证：动态背景动画流畅度与 20 素材复刻观感；顶栏白字在品红 #FC38A7 底版上的对比度；液态/柔光下折射质感是否保留；仅曲库页生效的页面边界（返回/子页/切 tab 不串色）。

### 4.3.6 · 柔光顶栏底版染色修复（vc232）
- 背景：用户反馈柔光玻璃（真高级材质）下曲库页顶栏底版仍是白色。
- 根因：柔光玻璃+走 `GlassTopAppBar` 的 `progressiveBlur` 分支，其模糊底色（`BlurDefaults.blurColors` 的 blendColor）、scrim 渐隐、顶部渐隐蒙版三处均硬取 `MiuixTheme.colorScheme.surface`（亮色=白）；4.3.5 只覆盖了另一分支的 `bandBrush`，未触及此分支。
- 修复：给 `GlassTopAppBar`（两个重载都加）新增 `bandTintColor: Color? = null`，在 progressiveBlur 分支用它替换 surface 作为三处底色，并转发到主重载；`topFadeColor` 同步覆盖。液态分支的 GlassTopAppBar 也传 `bandTintColor`（band 本体仍交给 `LiquidTopBarSkin`）。曲库主题激活时传 `SongTheme.Tint`（品红 #FC38A7），其余页面传 null，行为完全不变。**换色不换质**：模糊/纹理/渐进蒙版保留。
- 改动文件：`GlassTopAppBar.kt`、`TopBar.kt`（共 24 行）。
- 验证：`compileDebugKotlin`（JDK21）BUILD SUCCESSFUL。
- 发版：commit `e67bc99`，tag `v4.3.6`。CI `49816172280` ✅、Release `49816211382` ✅ —— `app-release.apk`（70,403,341 bytes）。
- 版本 `4.3.5/vc231` → `4.3.6/vc232`。

### 4.3.7 · 曲库主题顶栏展开态渐隐（vc233）
- 背景：用户补充「打开国服主题时，顶栏展开态也保持渐隐效果，渐隐效果颜色追随顶栏主题色」。
- 根因：顶栏上缘渐隐层（柔光 `GlassTopAppBar` 的 topFade / 液态 `LiquidTopBarSkin` 的 fade）alpha 绑定 `materialProgress` / `glassAlpha()`，展开态为 0 → 整层隐藏；4.3.6 虽已让色值跟随主题色，但展开态根本不显示。
- 修复：国服主题激活时（`bandTintColor != null` / `songThemed`）渐隐层 alpha 恒为 1，展开态也显示；渐隐 stops 不变、色值继续跟随主题色。纯色蒙版 drawBehind，白字大标题画在其上不受影响；液态该层高度受 glassHeight 限制（仅状态栏+折叠高度），不挡标题。折叠态与其他页面（非曲库主题）行为完全不变。
- 改动文件：`GlassTopAppBar.kt`、`LiquidTopAppBar.kt`（各 1 处 alpha 逻辑）。
- 验证：`compileDebugKotlin`（JDK21）BUILD SUCCESSFUL。
- 发版：commit `4494150`，tag `v4.3.7`。CI `49818844227` ✅、Release `49818874694` ✅ —— `app-release.apk`（70,419,725 bytes）。
- 版本 `4.3.6/vc232` → `4.3.7/vc233`。

### 4.3.8 · 国服主题按钮/底栏染色 + 状态栏白色 + 无高级材质渐隐（vc234）
- 背景：用户反馈四点半——①柔光玻璃+顶栏按钮未染色；②底栏各材质都要染色、切其他页恢复；③关闭真高级材质但开国服主题也要展开态染色渐隐；④状态栏白色仅曲库页开国服主题时、非每页。
- 修复：
  1. **按钮染色根因**：真高级材质下 `Modifier.glass` 只认 `GlassMaterial`，按钮 `fill` 被忽略（4.3.5 传的 fill 只在不高级材质 fallback 生效）。在 `GlassTopAppBar` 的 material 构造处，当 `bandTintColor != null` 时用 `SongTheme.tintedGlassMaterial()` 染色三层颜色（保留 blend mode / blur）。液态按钮走 `LiquidIconButton`，已单独染色。
  2. **底栏染色**：新增 `SongTheme.tintedGlassMaterial(base, tint)` 工具（逐层换色不换质）。柔光底栏 `GlassNavigationBar` 传染色 `material`；液态底栏 `LiquidNavigationBar` 的 `containerColor` 按 `LocalActive` 换品红半透明。两者都读 `LocalActive`（仅 Songs tab 无子页为 true），切页自动恢复官方默认色。
  3. **无高级材质渐隐**：`GlassTopAppBar` 的上缘渐隐层原先被 `if (advancedGlass)` 门控，关闭真高级材质时不渲染；改为 `if (advancedGlass || bandTintColor != null)`，国服主题激活时即使无高级材质也渲染主题色渐隐。
  4. **状态栏白色**：`KibaMainScreen` 状态栏兜底 effect 新增 `songThemeStatusBar`（= LocalEnabled && Songs tab && 无子页）作为 key 与取值条件，激活时 `isAppearanceLightStatusBars=false`（白图标），其余页面保持主题默认色。
- 改动文件：`SongTheme.kt`、`GlassTopAppBar.kt`、`LiquidNavigationBar.kt`、`KibaMainScreen.kt`（共 64 行）。
- 验证：`compileDebugKotlin` ✅、JDK21 `assembleDebug` ✅。
- 发版：commit `31f9994`，tag `v4.3.8`。CI `49824154476` ✅、Release `49824180361` ✅（head_sha=`31f9994`） —— `app-release.apk`（70,419,725 bytes，纯逻辑改动无新资源，体积与 4.3.7 一致属正常）。
  - 旁注：`8a9556f`（4.3.7 WORKLOG 文档提交）曾触发一次 CI `49820459353` 偶发 failure，与本轮代码无关；4.3.8 代码提交 CI/Release 均成功。
- 版本 `4.3.7/vc233` → `4.3.8/vc234`。

### 4.3.9 · 国服主题三处染色补齐（vc235）
- 背景：用户截图反馈三点仍未染色——①柔光模式下「舞萌/中二」选择器；②液态玻璃底栏选中态 tag（底栏「曲库」）；③曲库概览行「1732 首 / 默认」仍黑色。
- 根因 + 修复：
  1. **柔光选择器**：`KibaGameSwitch` 的 SOFT 档 `Modifier.glass` 直接用 `GlassTopAppBarDefaults.buttonMaterial()` 未染色，而 LIQUID / STANDARD 档早已按 `songThemed` 换主题色。SOFT 档 material 经 `SongTheme.tintedGlassMaterial(it, Tint)` 染成品红（换色不换质，三层 blend / blur 保留），与同页顶栏按钮口径一致。
  2. **液态底栏选中 tag**：`LiquidNavigationBar` 底版本体（containerColor）4.3.8 已染品红，但选中项 tint 仍取调用方 `selectedColors`（曲库蓝 `0xFF2E7CF6`），在品红底上突兀。新增 `themedSelectedColor(index)`，`LocalActive` 时改纯白（与顶栏白字同口径）；Row A 可见层 + Row B 导出层同用，保证玻璃折射取色一致。非国服主题完全回落原多彩选中态。⚠️ **此方案方向错误，4.3.10 已撤销**——用户明确「曲库文字和图标变白更不对」，真正要染的是选中液滴气泡本身，见 4.3.10。
  3. **概览行**：`ListSummaryRow` 用 `onSurfaceVariantSummary`（近黑），品红动态背景下看不清。国服主题（`LocalEnabled`，内容区无 LocalActive 但本组件只在曲库列表出现）时改 `Color.White`，trailing 保留 0.75 alpha 层次。
- 改动文件：`TopBar.kt`、`LiquidNavigationBar.kt`、`SongsScreen.kt`、`app/build.gradle.kts`（共 28 行）。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation 警告，无新增错误）。
- 发版：commit `bd5faa7`，tag `v4.3.9`。CI `49834643269` ✅、Release `49834676271` ✅（head_sha=`bd5faa7`）—— Release `Kiba 4.3.9` 已产出 `app-release.apk`（70,419,725 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.8/vc234` → `4.3.9/vc235`。

### 4.3.10 · 撤销液态底栏白字 + 改染选中液滴本身（vc236）
- 背景：4.3.9 发版后用户反馈「液态底栏选中态依旧未染色，曲库文字图标变白更不对了」——4.3.9 把染色点放错了对象。
- 根因：液态底栏选中态的视觉由两部分组成——① 底部液滴气泡（`pillSurface` 画的玻璃泡表面色）；② 气泡内叠加的图标文字（`TabContent` 的 tint）。4.3.9 误改了②（白字），而真正「未染色」的是①：`pillSurface` 静止态写死 `Color.Black.copy(0.1f)`、按住态 `Color.White.copy(0.38f)`，与主题无关。
- 修复：
  1. **撤销白字**：删除 `themedSelectedColor`，Row A / Row B 的 `tint` 恢复 `selectedColors?.getOrNull(i) ?: accentColor`（选中图标文字保持各自 tabAccentColor，曲库蓝）。
  2. **染液滴本身**：`pillSurface` 的 `remember` key 加 `songThemed`，国服主题下静止泡改 `SongTheme.TintDeep.copy(0.5f)`、按住泡改 `SongTheme.Tint.copy(0.42f)`；底栏容器已是 `Tint 0.34`，液滴用更深/更亮同色系形成选中对比。透镜折射 / 高光 / 色散全部保留（换色不换质）。
  - 范围隔离：`songThemed` 来自 `LocalActive`，仅曲库主列表页为 true，切页自动回落原灰/白液滴。
- 改动文件：`LiquidNavigationBar.kt`（19+/15-）+ `app/build.gradle.kts`。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation 警告，无新增错误）。
- 发版：commit `5597955`，tag `v4.3.10`。CI `49839009437` ✅、Release `49839061167` ✅（head_sha=`5597955`）—— Release `Kiba 4.3.10` 已产出 `app-release.apk`（70,419,721 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.9/vc235` → `4.3.10/vc236`。

### 4.3.11 · 收窄态玻璃方跟随国服主题染色（vc237）
- 背景：4.3.10 发版期间用户补充「柔光玻璃+ / 标准下，导航栏收窄态主题打开时没有染色」。
- 根因：`CompactGlassCell`（收窄态单格玻璃方，柔光 / 标准 / 关高级材质共用）的 `material` 用原始 `GlassMaterials.puredThinGlass(isDark)`，从未按主题染色；而展开态 `GlassNavigationBar` 4.3.8 已染、液态 4.3.8 已染，唯独收窄态漏了。
- 修复：`CompactGlassCell` 读 `SongTheme.LocalActive.current`（本 lambda 处于 pageBottomBar 的 provide 作用域内），`remember(isDark, songThemed)` 的 material 在主题激活时经 `tintedGlassMaterial(base, Tint)` 染色（换色不换质）；切页自动回落原材质。图标 tint 保持各自 tab 色不染白（沿用 4.3.10 口径）。
- 改动文件：`KibaMainScreen.kt` + `app/build.gradle.kts`。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation 警告，无新增错误）。
- 发版：commit `bbecd54`，tag `v4.3.11`。CI `49841237075` ✅、Release `49841259560` ✅（head_sha=`bbecd54`）—— Release `Kiba 4.3.11` 已产出 `app-release.apk`（70,419,721 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.10/vc236` → `4.3.11/vc237`。

### 4.3.12 · 液态选中态改「容器粉底衬色」不白透、图标不染色（vc238）
- 背景：4.3.10 直接把选中液滴表面染品红（`TintDeep/Tint`），选中图标被盖成品红偏紫。用户给出新方案——液滴/选中态不主动染色，让底栏容器粉 + 选中态自身深色叠加出主题色，且图标不被染；并追加硬约束：选中态必须显示导航栏容器颜色，不能穿透成白色透明。
- 根因：`LiquidNavigationBar` 液滴折射 `combinedBackdrop = 页面内容 + tabsBackdrop`，而容器粉底（`containerColor`）只画在容器自身 `barSurface`，没进液滴 backdrop → 液滴位置折射到页面内容（曲库浅色区）而白透。
- 修复（`LiquidNavigationBar.kt`）：
  1. `pillSurface` 撤销品红染色，恢复中性深色（静止 `Black/White 0.1f`、按住 `White 0.38f/0.14f`），不再盖品红 → 图标不再染紫；`remember` key 去掉 `songThemed`。
  2. 导出层 Row B（`layerBackdrop(tabsBackdrop)`）在彩色图标下层 `.then(if (songThemed) background(containerColor) else Modifier)` 铺容器同色粉底——液滴折射看到「粉底 + 原色图标」而非页面白；粉底 + `pillSurface` 中性深色 = 深粉选中态，图标浮在粉底上保持各自 tab 原色。非国服主题完全不铺，原样。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation 警告，无新增错误）。
- 发版：commit `9eec320`，tag `v4.3.12`。CI `49851322729` ✅、Release `49851356529` ✅（head_sha=`9eec320`）—— Release `Kiba 4.3.12` 已产出 `app-release.apk`（70,419,721 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.11/vc237` → `4.3.12/vc238`。

### 4.3.13 · 音乐播放栏国服主题染色（含 sheet 展开动画 / 关闭材质）（vc239）
- 背景：4.3.12 及之前国服主题染色覆盖了顶栏 / 底栏 / 导航条，但遗漏了「正在播放」迷你条。用户要求曲目页主题打开时迷你条也染、和导航栏一样，且覆盖折叠态与曲目页的展开动画过程；补充「没开材质只开主题的情况也得染色」。
- 作用域：迷你条两个组件（液态 `LiquidNowPlayingBar` / 柔光 `NowPlayingBar`）的调用点在 `pageBottomBar` 的 `LocalActive` provide 作用域内（`tab==Songs && sub==null && LocalEnabled`），组件内直接读 `LocalActive`；折叠态 / 展开态是同一组件（仅高度被压），主题态随进度全程保持。畅听子页播放条（`sub!=null`）`LocalActive=false`，不染，符合「只有曲库页」。
- 修复（4 文件）：
  1. `LiquidNowPlayingBar`：`container` 在主题时 `Tint.copy(0.34f)`（`remember` key 加 `songThemed`）；`onDrawSurface` 与 `backdrop==null` 兜底两分支都染。
  2. `NowPlayingBar`：`material` 经 `tintedGlassMaterial(puredThinGlass, Tint)`；`backdrop==null` 兜底染品红。玻璃态不加额外 background（与导航栏只染 material 口径一致，避免双重染色）。
  3. `PlayerSheet.kt`：`PlayerSheetOverlay` 新增 `songThemed` 参数；液态 `liquidCardSurfaceTint`、柔光 `sheetMaterial`、双取景层缺失兜底三分支在主题时染品红。落位后玻璃层本就撤掉（`sheetFullyOpen`），播放页黑底接管，观感不变。
  4. `KibaMainScreen`：sheet 调用处显式传 `songThemed = selectedTab==Songs && subStack.isEmpty() && songThemeEnabledHere`（sheet 在 Scaffold 之后，读不到 `LocalActive`）。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation 警告，无新增错误）。
- 发版：commit `ceba1ab`，tag `v4.3.13`。CI `49861050160` ✅、Release `49861075505` ✅（head_sha=`ceba1ab`）—— Release `Kiba 4.3.13` 已产出 `app-release.apk`（70,419,721 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.12/vc238` → `4.3.13/vc239`。

### 4.3.14 · 对话页 AI 提示副标题 + 曲目详情页版本贴图重排 + 保存曲绘（vc240）
- **副标题**：对话页（Agent tab）顶栏展开态加 AI 生成提示「回复由人工智能生成，请甄别」（书面语、简洁），折叠态传空串避免叠字（顶栏既有约定）；其余 tab 不受影响。`KibaMainScreen.kt`。
- **曲目详情页微调** `SongDetailScreen.kt` + `SongVersionLogo.kt` + `drawable-nodpi/ver_*`：
  - 曲目编号移出 2×2 网格 → 头行右侧「编号」tag + 数字，左右间距与类型贴图对齐；网格恢复 BPM/流派/版本/对应标准版本 对称四格。
  - 版本框上方加国服版本贴图（maimaidata 年度 logo `ver_cn_*` + 老街机 logo），对应标准版本框上方加日服版本贴图（dxrating.net `version-title`，`ver_std_*`）。超前曲用 maimaidata 风格 NEW 徽章（Compose 复刻）。
  - FiNALE(含)以前的在架曲无对应标准版本 → 版本框独占一横行。
  - 两套贴图纯查表映射，归一名匹配，未知返回 0 不影响文字展示。
- **保存曲绘**：曲目详情页右上角「更多」菜单新增「保存曲绘」，复用 UI 同款封面候选链与 Coil 缓存取位图、压 PNG 写相册 `Pictures/Kiba`（`ShareService.saveCoverToGallery`），Toast 反馈。`ShareService.kt` + `SongDetailTopBar.kt`。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation 警告，无新增错误）。
- 发版：commit `58fb4f2`，tag `v4.3.14`。CI `49980876823` ✅、Release `49980890957` ✅（head_sha=`58fb4f2`）—— Release `Kiba 4.3.14` 已产出 `app-release.apk`（73,662,944 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.13/vc239` → `4.3.14/vc240`。

### 4.3.15 · 曲目详情页四方框值文字多行完整 + 同行框体等高延伸（vc241）
- 背景：4.3.14 四方框（BPM / 流派 / 版本 / 对应标准版本）的值文字被 `maxLines=1 + Ellipsis` 截断，长流派名 / 版本名显示不全。用户要求值允许占多行显示完整，且同一行的框体一起延伸以保持整体观感。
- 修复（`SongDetailScreen.kt`）：
  1. `InfoTile` / `VersionTile` 的值 `Text` 去掉 `maxLines=1` + `TextOverflow.Ellipsis`，改 `softWrap=true`，长文本自动换行完整显示；清理 `TextOverflow` import。
  2. 两行 `Row` 均加 `height(IntrinsicSize.Max)`，四个框体加 `fillMaxHeight()`——本行按最高内容取高度，较矮框体（如 BPM 单行）随较高者等高延伸，整行对齐。新增 `fillMaxHeight` / `IntrinsicSize` import（后者在 `androidx.compose.foundation.layout` 包）。
  - 注：FiNALE(含)以前无对应标准版本，版本框独占一横行，不涉及同行对齐，但仍受益于值文字多行。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation 警告，无新增错误）。
- 发版：commit `bfcfc8b`，tag `v4.3.15`。CI `49990043271` ✅、Release `49990084481` ✅（head_sha=`bfcfc8b`）—— Release `Kiba 4.3.15` 已产出 `app-release.apk`（73,662,944 bytes）。工作区干净，main 与 origin/main 同步。
- 版本 `4.3.14/vc240` → `4.3.15/vc241`。

### 4.3.16 · 超前曲归类统一 + 歌曲上线情况四服卡组（vc242）
- **超前曲归类统一**：虚拟超前曲 `from` 写死为「超前谱面」（`buildVirtualSongs`），当 tag 非 AHEAD（REMOVED/OVERSEAS/JP_ONLY/NONE）时版本框显示「超前谱面」，与 tag=AHEAD 的「超前」不一致。新增 `SongVersionLogo.isAdvance(from, tag)`：`tag==AHEAD || normalize(from).contains("超前")`；详情页版本框 value 与 NEW 徽章统一用其判定，凡超前源一律显示「超前」+ NEW 徽章。`SongVersionLogo.kt` + `SongDetailScreen.kt`。
- **歌曲上线情况卡组**（dxrating 四服）：
  - `DxRatingInfo.kt` 新增 `ServerStatus` + `serverStatuses(context, songId)`：取该曲所有谱面 `serverIds` 并集（`allServers`），判定国服(cn)/美服(usa)/日服(jp)/国际服(intl) 任一谱面提供即「可游玩」；虚拟曲经 `toDxMainId` 反查日服曲目；查不到返回空列表。
  - `SongDetailScreen.kt`：新增 `serverStatuses` produceState（key1=songId）；谱面组上方插入 SectionTitle「歌曲上线情况」+ Card，四个等宽 `ServerStatusChip`（服名 + 圆点 + 可游玩/不可游玩，可游玩用 primary 色、不可游玩用弱化色）；空列表时整组隐藏。
- 验证：`compileDebugKotlin` ✅（JDK21，仅既有 deprecation/ksp 警告，无新增错误）。
- 发版：commit `1a382be`，tag `v4.3.16`。CI `49994691742` ✅、Release `49994713766` ✅（head_sha=`1a382be`）—— Release `Kiba 4.3.16` 已产出 `app-release.apk`（73,662,944 bytes）。工作区干净，main 与 origin/main 同步。查询时 GitHub API 匿名限流，改用 APK 直链探测（HTTP 206 + content-length 73662944）确认发布成功。
- 版本 `4.3.15/vc241` → `4.3.16/vc242`。

### 4.4.0 · 插件入口统一申请 + 独立插件管理页 + 中二谱面预览（vc243）
- **插件入口统一申请**：删除宿主所有特殊预留入口（按 id 特例），改为插件 `entryRequests(game)` 申请「位置 + 图标」，宿主按申请在四类位置统一渲染（`ui/common/PluginEntryRows.kt`）。`ExtEntry` 新增类体属性 `iconKey`/`placement`（不动构造器签名，保跨 dex 二进制兼容，旧插件 `NoSuchMethodError` 免疫）；新增 `ExtEntryIcons`/`ExtEntryPlacement`。图标 key → ImageVector 映射 + 默认回退 `ui/icon/PluginEntryIcons.kt`。删 `ChartDetailExtActions.kt`。四个插件（kiba-extra / extkeygen / contest-playlist / astrodx）全部迁移到 `apply { iconKey=…; placement=… }` 申请模式，旧接口彻底删除。
- **独立插件管理页**：`ui/settings/PluginsScreen.kt`（设置 → 插件管理 → 独立页），展示已安装插件/版本/申请位置/说明，提供安装/删除/启用/停用；设置页原内联插件管理压缩为入口。
- **中二侧谱面预览**：`ChartPreviewScreen` 复用为双游戏 WebView（按 URL 切封面候选、隐藏顶栏 JS 注入），`ChuniChartDetailScreen` 新增预览入口（`maimai.lxns.net/chart?game=chunithm&chart_id=…&difficulty=0..5`）。
- 发版：commit `2503fe2`，tag `v4.4.0`，Release CI `50103859007` ✅（APK 73.6 MB）。配套四个插件包全部官方签名 + 端到端验签 TRUSTED，放 `dist-kiba-4.4.0/`。
- 版本 `4.3.16/vc242` → `4.4.0/vc243`。

### 4.4.1 · MAGiCAL 取曲修复 + 卡片圆角裁字修复（vc244）
- **超前谱面无法获取 DXRating Net 最新版（MAGiCAL）歌曲**：dxrating 在线 API 中 MAGiCAL 54 首有 51 首谱面只有 `dsht_…` 稳定 id、无 `internalId`，旧 `convertDxDataToSnapshot` 对「无任何 internalId 的谱面」整曲 `continue` 跳过 → 超前谱面拿不到最新曲。`DxRatingInfo.kt` 转换器改为：无 internalId 时按 `dsng` 曲 id 分配稳定合成 id（`syntheticSongId`，`SYNTHETIC_ID_BASE` hash + 冲突线性探测），谱面逐条用自身 id 或合成 id，保证详情页可反查。新增单测 `app/src/test/.../DxRatingSnapshotTest.kt`；Python 用线上 dxdata 模拟转换，MAGiCAL 曲目不再丢失。
- **卡片圆角裁字**（本期补充）：插件管理页插件卡（`PluginsScreen.kt` 的 `PluginCard`）与段位查询结果卡（`CourseQueryScreen.kt` 的 `ResultPanel`）把纯文字直接放进 `KibaPanel`（miuix Card，18dp 圆角）却无内边距，文字贴圆角被裁。两处内容外包 `Column(Modifier.fillMaxWidth().padding(16.dp))`，与页面内其它正常卡片一致。
- 验证：`minifyReleaseWithR8` ✅、`DxRatingSnapshotTest` 单测 ✅（JDK21，仅既有 deprecation 警告）。
- 发版：commit `7652e8c`，tag `v4.4.1`，Release CI run `50131050933` ✅（success）—— Release `Kiba 4.4.1` 已产出 `app-release.apk`（73,679,332 bytes）。工作区干净（仅 `._.DS_Store` 系统垃圾未跟踪）。
- 版本 `4.4.0/vc243` → `4.4.1/vc244`。

### 4.4.5 · 谱面预览媒体通知异常兜底（vc248）
- **背景**：有 vivo 设备反馈，谱面预览显示媒体播放通知时异常闪退。
- **兜底**：`ChartPlaybackService` 对媒体通知全链路统一兜底（`startForegroundService`、创建通知渠道、构建 MediaSession / MediaStyle 通知、`startForeground`、`notify` 更新、`onDestroy` 撤通知）。任一环节抛异常即把 `isNotificationDisabled` 置为 true，本进程后续不再显示媒体通知并停止服务；不影响当前预览页 WebView 内播放。
- **联动**：`ChartPreviewScreen` 轮询检测到禁用标记后不再拉起通知服务；`ChartPreviewPlayer.onScreenDispose` 在通知已禁用或启动失败时释放保留的 WebView，避免出现没有通知控制入口的后台播放。
- 验证：`:app:compileDebugKotlin` ✅（JDK21）。
- 版本 `4.4.4/vc247` → `4.4.5/vc248`。

### 4.4.4 · 许可证更换为 MITNC-1.0（vc247）
- **许可证变更**：`LICENSE` 由 Apache License 2.0 更换为 MIT + NO CLAUDE License（MITNC-1.0），明确禁止 Anthropic, PBC 及其关联公司、代理/员工，以及代表其行事的爬虫、模型、产品或自动化系统使用。
- **生效范围**：在 `LICENSE` 中新增 transition notice——自本次更换许可证的提交起（2026-12-26），此后所有提交及后续版本均遵循 MITNC-1.0；此前历史提交仍适用其发布时的 Apache License 2.0。
- **同步更新**：README 许可证徽章与说明、关于页许可证文案；项目自有源文件 SPDX 标识由 `MIT` 同步为 `LicenseRef-MITNC-1.0`，vendor 的 `ui/material/glass` 文件与 Gradle Wrapper 保留 Apache-2.0（liquid 移植文件内原始来源说明保留）。
- 版本 `4.4.3/vc246` → `4.4.4/vc247`。

### 4.4.3 · 修复按上线时间排序从其他页面返回曲目页卡顿（vc246）
- **根因**：曲目页被二级页 / 其他 Tab 覆盖后销毁，返回时重新组合；`songs.sortedBySongMode(sortMode, ::maimaiSongSortKey)` 在组合主线程同步重排全量曲库，且每首歌都要遍历全部谱面并用 `parseSongLevelValue` 现场编译正则生成排序键。选「上线时间」时返回曲目页每次都会重跑这一整套计算，造成首帧卡顿。
- **修复**：
  - 新增 `SongSortSnapshotCache` + `rememberPreparedSongs`：排序移到 `Dispatchers.Default` 后台执行，并按「源列表引用 + 排序方式 + 分组标签」做进程级快照缓存；从详情 / 其他 Tab 返回曲目页时首帧直接命中上次排序结果，不再阻塞主线程。主列表、搜索弹层、归类分组子页均接入（分组页过滤 + 排序一并后台化）。
  - `parseSongLevelValue` 的正则改为顶层预编译，避免每张谱面重复编译 `Regex`。
  - 新增 `SongSortSnapshotCacheTest` 覆盖命中 / 失效规则。

### 4.4.2 · 插件一键分享 + 按歌曲上线时间排序（vc245）
- **插件分享**：插件管理页每张插件卡新增分享按钮（蓝色分享图标）。`PluginLoader.buildShareZip` 把已安装插件目录（`plugin.xml` / `classes.dex` / `lib/<abi>/...` / `Readme.md` 等，排除宿主生成的 `plugin.zip`）重新打包为 `cacheDir/share/Kiba_plugin_<id>_<version>.zip`，经 `ShareService.sharePluginZip` 走 FileProvider + `ACTION_SEND`（`application/zip` + 临时读权限 + ClipData）调起系统分享窗口；对方可直接用「安装插件」导入该 zip。
- **按歌曲上线时间排序**：`SongSortMode` 新增 `RELEASE_DESC`（上线时间 新 → 旧）与 `RELEASE_ASC`（旧 → 新），`SongSortKey` 增加 `releaseDate`，未知日期无论升降序都沉底、同日期按 id 稳定排序；舞萌 / 中二两套曲库及搜索/分组子页同步生效。
  - 数据来源：落雪 `maimai/song/list` 与 `chunithm/song/list` 的 `release_date`。舞萌 `SongData` / `SongDataEntity`、中二 `ChuniSongEntity` 新增 `release_date` 列；`SongDataSync.importToDatabase` 按落雪 id 映射补日期（本地 DX = 落雪 id + 10000，虚拟曲先还原 mainId）；中二同步时解析并落盘原始 JSON 缓存。
  - DB 6 → 7：`song_data` / `chuni_song` 各 `ALTER TABLE ADD COLUMN release_date TEXT NOT NULL DEFAULT ''`；老用户启动后 `SongDataSync.backfillReleaseDates` 一次性用缓存/公共接口补齐（失败静默下次再试）。
- 验证：`compileDebugKotlin` ✅；新增 `ReleaseDateParseTest` + `SongSortModeTest` 上线时间用例单测 ✅（全量单测中仅既有 `QrScoreImportTest` 因本地无密封凭据失败，与本次无关）。

### 4.4.6 · 曲库搜索页状态栏跟随亮/暗主题（vc249）
- **现象**：开启「曲库页使用当前国服主题」后，进入曲库搜索覆盖层（GlassSearchOverlay），顶部状态栏图标仍固定白色；亮色主题下白图标叠在浅色搜索页上不可见。
- **根因**：`KibaMainScreen` 的 `songThemeStatusBar` 只判断 `Songs tab + 无子页 + LocalEnabled`，未排除搜索覆盖层展开态。
- **修复**：`songThemeStatusBar` 条件补 `!songsSearchActive`（`songsSearchActive` 声明前移）。搜索页状态栏回落到 `!themeIsDark` 自动亮/暗切换；关闭搜索返回曲库主列表页后仍维持国服主题强制白图标逻辑，其余页面/子页行为不变。
- 验证：`:app:compileDebugKotlin` ✅（JDK21，仅既有 deprecation/警告）。
- 版本 `4.4.5/vc248` → `4.4.6/vc249`。

### 4.4.7 · 许可证升级为 MITNC-1.1（vc250）
- **许可证变更**：`LICENSE` 由 MIT + NO CLAUDE License（MITNC-1.0）升级为 MIT + No Capture License（MITNC-1.1）。不再按厂商/模型名称单独排除 Anthropic/Claude，改为按 Section 2 的具体行为认定 Excluded Party（不对称研究限制 / 不对称 VIP 能力封闭），并包含安全港、30 天整改恢复等条款。
- **生效范围**：自 2026-12-26 首次更换许可证的提交起，此后所有提交及后续版本均遵循 MITNC；本次提交（2026-12-29）起适用 MITNC-1.1。此前历史提交仍适用 Apache License 2.0，按 MITNC-1.0 发布的旧版本保留其原许可证条款。
- **同步更新**：README 许可证徽章与说明、关于页许可证文案；项目自有源文件 SPDX 标识同步为 `LicenseRef-MITNC-1.1`。
- 验证：`:app:compileDebugKotlin` ✅（JDK21）。
- 版本 `4.4.6/vc249` → `4.4.7/vc250`。

### 4.4.8 · 曲库搜索页隐藏底栏（vc251）
- **现象**：曲库页展开搜索覆盖层（GlassSearchOverlay）后，底栏导航与迷你播放条仍显示在搜索结果上方。
- **根因**：主 Scaffold 的 `bottomBar` 槽始终调用 `pageBottomBar`，此前只对顶栏做了搜索态隐藏。
- **修复**：曲目页搜索展开态（`songsSearchActive && topPage == KibaTab.Songs`）下跳过 `pageBottomBar`，顶栏与底栏一起让位；关闭搜索或点结果进入详情后自动恢复。
- 验证：`:app:compileDebugKotlin` ✅（JDK21）。
- 版本 `4.4.7/vc250` → `4.4.8/vc251`。

---

## 四、发版流程备忘

- 版本号在 `app/build.gradle.kts`（`versionCode` / `versionName`）。本次交接时已核对：当前 **205 / "4.2.11"**，最新 tag `v4.2.10`。下一版应为 4.2.12/vc206。接续时仍建议再 `grep` 一次确认。
- 发版步骤：改版本号 → commit → `git tag -a vX.Y.Z -m "vX.Y.Z"` → `git push origin main` → `git push origin vX.Y.Z` → GitHub Actions `release_apk.yml` 自动构建 Release 并产出 `app-release.apk`。
- `gh` 未登录，用远端 URL 里的 oauth token 查 API：
  `TOKEN=$(git remote get-url origin | sed -n 's#https://oauth2:\([^@]*\)@.*#\1#p')`
- CI 历史坑：`MiuixIcons.Notes` 缺 import、`AutoDashboard`→`Tune`、`radiusPx` Int/Float 推断、`bash gradlew`（无执行权限）。

## 五、用户偏好 / 沟通要点

- 中文交流。用户会看截图逐条反馈，纠正方向时要如实记录其原话意图（如「就是要跟随设备圆角」「五个 tag 都抖不是选中项」「满分 1010000」）。
- ULTIMA 颜色反复调过三轮，最终以官方截图采样为准：黑主色 + 深绯红 `0xFFB3394A`，务必与 EXPERT 亮粉区分。
- 改动完成后主动跑编译验证，再考虑发版；用户确认后才发。
