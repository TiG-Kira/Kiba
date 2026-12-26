# Kiba 插件开发指南

Kiba 支持在**不修改宿主 APK** 的前提下，通过运行时动态加载的插件扩展功能：
实现一个入口类、打成 zip 包、在 App「设置 → 插件」里导入即可。
参考实现：[AstroDX-Chart-Player](https://github.com/TiG-Kira/AstroDX-Chart-Player)（谱面游玩器）。

---

## 目录

1. [架构与加载机制](#1-架构与加载机制)
2. [插件包格式](#2-插件包格式)
3. [信任分级：官方插件与社区插件](#3-信任分级官方插件与社区插件)
4. [快速上手](#4-快速上手)
5. [Provider 挂接点全表](#5-provider-挂接点全表)
6. [宿主服务 HostServices](#6-宿主服务-hostservices)
7. [插件页面契约（Compose）](#7-插件页面契约compose)
8. [打包与签名](#8-打包与签名)
9. [兼容性铁律](#9-兼容性铁律)
10. [崩溃兜底与生命周期](#10-崩溃兜底与生命周期)
11. [插件间通信](#11-插件间通信)

---

## 1. 架构与加载机制

- 插件是一个 zip 包，内含你编译出的 `classes.dex` 与一份 `plugin.xml` 清单；
  宿主解压到应用私有目录后，用 `DexClassLoader` 加载，
  **parent = 宿主 ClassLoader**（双亲委派）：宿主已有的类（core-host 契约、miuix、
  Compose、Kotlin 标准库等）由宿主统一提供，插件 dex 里**不应打入这些依赖**。
- 入口类必须**有无参构造**且实现 `com.kira.kiba.core.host.AppExtensions.Provider`。
- 契约层 core-host 是一个纯接口模块（`AppExtensions.kt`，无实现、无功能语义）：
  宿主与插件分属不同 classloader，但 core-host 类走双亲委派由宿主提供，
  双方持有的是**同一个类、同一个实例**——这是挂接点与 CompositionLocal 能跨层工作的基础。
- 加载时机：Application.onCreate 批量加载已安装插件 + 用户手动导入时即时加载。
  单个损坏插件只影响自身，宿主行为不变。

## 2. 插件包格式

```
your-plugin.zip
├── plugin.xml      # 清单（必填：id / name / entry）
├── classes.dex     # 插件代码（宿主已有依赖 compileOnly，不打入 dex）
├── lib/<abi>/*.so  # 插件自有 native 库（可选，如 lib/arm64-v8a/libxxx.so）
└── Readme.md       # 开发者说明（宿主不解析，可选）
```

`plugin.xml`：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugin>
    <id>com.example.myplugin</id>
    <name>我的插件</name>
    <version>1.0.0</version>
    <summary>一句话介绍（插件管理页展示）</summary>
    <entry>com.example.myplugin.MyPlugin</entry>
    <!-- <signature>…</signature> 官方签名插件才填，见 §3/§8 -->
</plugin>
```

约束：

- `id` 只允许 `[A-Za-z0-9._-]`，是插件在宿主侧的唯一标识（同 id 导入 = 覆盖升级，
  插件的持久化数据如 shared_prefs 不在安装目录内，升级天然保留）；
- 包体积上限 256 MB（防 zip 炸弹）；打包工具多包一层根目录没关系，宿主能自动定位；
- 同 id 覆盖安装 = 升级，`version` 建议遵守 semver（仅展示用，不做比较）；
- 宿主「插件管理」页可将已安装插件重新打包为同格式可安装 zip 并调起系统分享窗口。

## 3. 信任分级：官方插件与社区插件

安装时宿主用内置公钥对插件验签（SHA256withECDSA，签名内容 =
`id|version|entry|sha256(classes.dex)`）。结果分两级：

| 能力 | 官方签名插件（trusted） | 社区插件（未签名/验签失败） |
|---|---|---|
| 展示类挂接点：账户页条目、工具箱条目、谱面详情页按钮、插件页 | ✅ | ✅ |
| 数据流挂接点：额外成绩源、成绩刷新接管、常规源遮蔽、直连账户顶栏 | ✅ | ❌ 不参与 |
| `HostServices` | 完整版（含 `publishRecords` 发布成绩） | **只读裁剪版**（发布类方法静默 no-op） |
| 被其他插件寻址（`extensionAction` 目标） | ✅ | ❌ |

> 签名密钥由官方（Kira / Kira Studio）掌握，社区插件**不需要也无法**获取签名——
> 社区插件的定位是「展示与工具类扩展」；如需成绩数据流能力，提 PR / Issue 与官方对接。
> 未配置签名时所有插件一律按社区插件处理，宿主功能不受影响。

## 4. 快速上手

### 4.1 工程结构

推荐照抄 [AstroDX-Chart-Player](https://github.com/TiG-Kira/AstroDX-Chart-Player) 的结构：
一个 Android library 模块产出 dex，再把 Kiba 仓库的 core-host 源码模块挂进来做契约编译：

```kotlin
// settings.gradle.kts —— 把 Kiba 仓库的 core-host 挂进来
// 解析优先级：环境变量 KIBA_DIR > local.properties 的 kiba.dir > ../Kiba
include(":plugin")
include(":core-host")
project(":core-host").projectDir = kibaDir.resolve("core-host")
```

```kotlin
// plugin/build.gradle.kts（关键部分）
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")   // AGP 9 内置 Kotlin，无需 kotlin-android
}

android {
    namespace = "com.example.myplugin"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildFeatures { compose = true }
}

dependencies {
    // ⚠️ 全部 compileOnly：运行时由宿主 APK 提供，一律不打入 dex
    compileOnly(project(":core-host"))
    val miuixVersion = "0.9.5-rc03"
    compileOnly("top.yukonga.miuix.kmp:miuix-ui-android:$miuixVersion")
    compileOnly("androidx.compose.runtime:runtime:1.8.3")
    compileOnly("androidx.compose.ui:ui:1.8.3")
    compileOnly("androidx.compose.foundation:foundation:1.8.3")
    compileOnly("androidx.compose.animation:animation:1.8.3")
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
```

> 版本对齐很重要：Compose / miuix / coroutines 只在编译期用于签名检查，
> 运行时用的是宿主 APK 里的同一批类。版本差太多可能出现编译过、运行时行为不一致。
> 以宿主当前版本为准（Kiba 4.x：Compose 1.8.x · miuix 0.9.5-rc03 · coroutines 1.9.x）。

### 4.2 最小可用插件

```kotlin
package com.example.myplugin

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import com.kira.kiba.core.host.AppExtensions
import top.yukonga.miuix.kmp.basic.ScrollBehavior

class MyPlugin : AppExtensions.Provider {

    private var host: AppExtensions.HostServices? = null

    override fun onApplicationInit(app: Application) {
        // SpUtil / DB 均已就绪；恢复你自己的持久化状态
    }

    override fun onHostReady(services: AppExtensions.HostServices) {
        // 保存宿主服务引用，之后经它调用宿主能力（曲库检索等）
        host = services
    }

    override fun pluginInfo() = AppExtensions.PluginInfo(
        id = "com.example.myplugin",
        name = "我的插件",
        version = "1.0.0",
        summary = "做什么的一句话介绍",
    )

    override fun pluginEnabled() = true

    override fun onPluginEnableRequested(context: Context): Boolean {
        // 需要激活/验证的插件在这里做：通过→持久化启用并 return true；
        // 拒绝→打开你自己的验证页面并 return false（宿主保持关闭）
        return true
    }

    override fun onPluginDisabled(context: Context) {
        // 停用全部能力并持久化——不覆写会导致开关「关不上」
        // （宿主复验 pluginEnabled() 仍返回 true）
    }

    // 演示：在谱面详情页加一个按钮，点开后进入全屏插件页
    override fun chartDetailActions(origin: AppExtensions.ExtChartOrigin) =
        listOf(AppExtensions.ExtChartAction(id = "myplugin.hello", title = "打个招呼"))

    override fun onChartDetailAction(actionId: String, detail: AppExtensions.ExtChartDetail) {
        if (actionId != "myplugin.hello") return
        // 记下上下文，再打开自己的插件页
        AppExtensions.pageOpener?.invoke("myplugin.page", "打个招呼")
    }

    override fun extPageContent(id: String): (@Composable (ScrollBehavior) -> Unit)? {
        if (id != "myplugin.page") return null
        return { scrollBehavior -> MyPage(scrollBehavior) }
    }
}
```

### 4.3 使用宿主能力（HostServices）

```kotlin
suspend fun demo(host: AppExtensions.HostServices) {
    val songs: List<AppExtensions.ExtSong> = host.songSearch("new world", limit = 20)  // 国服正式曲
    val song: AppExtensions.ExtSong? = host.songById(1145)
    val chart: AppExtensions.ExtChartInfo? = host.chartInfo(1145, 3)          // 定数/等级
    val notes: AppExtensions.ExtChartNotes? = host.chartNotes(1145, 3)        // 物量
    val record: AppExtensions.ExtRecord? = host.recordById(1145, 3)           // 本地机台成绩
    val versions: List<String> = host.songVersions()                          // 全部「添加版本」
    val batch: List<AppExtensions.ExtSong> = host.songsFrom("MAIMAI 2.0")     // 按版本批量取曲

    // 超前曲（虚拟曲）走独立接口；开关关闭时 advance 接口返回空
    val advance: List<AppExtensions.ExtSong> = host.advanceSongSearch("...", limit = 20)
    val advanceOne: AppExtensions.ExtSong? = host.advanceSongById(2_000_123)
    host.toast(context, "找到 ${songs.size} 首正式曲 / ${advance.size} 首超前曲")
}
```

## 5. Provider 挂接点全表

全部方法都有默认实现，**只覆写你需要的**（这也是跨版本二进制兼容的要求，见 §9）。

### 生命周期与元信息

| 方法 | 说明 |
|---|---|
| `onApplicationInit(app: Application)` | 注册完成后回调，SpUtil/DB 已就绪 |
| `onHostReady(host: HostServices)` | 宿主服务注入，**保存这个引用** |
| `pluginInfo(): PluginInfo?` | 元信息；返回 null 不进插件管理列表 |
| `pluginEnabled(): Boolean` | 当前启用态（插件自行持久化，宿主会实时复验） |
| `onPluginEnableRequested(context): Boolean` | 用户点开开关：插件自行验证，true=启用，false=宿主保持关闭 |
| `onPluginDisabled(context)` | 用户关开关：停用全部能力并持久化 |

### 成绩数据流（⚠️ 仅官方签名插件参与）

| 方法 | 说明 |
|---|---|
| `extraScoreSources(game): List<ExtSource>` | 追加在常规源之后的额外成绩源选项 |
| `activeExtraSource(game): ExtSource?` | 当前生效的额外源；null=常规源生效 |
| `onExtraSourcePicked(game, index)` / `onRegularSourcePicked(game)` | 用户切换源时的通知 |
| `regularSourceMasked(game): Boolean` | true=账户页隐藏常规源登录/更新入口 |
| `consumeRecordsRefresh(game): Boolean` | 返回 true=本游戏成绩刷新由插件接管 |
| `directAccountState(game): ExtDirectAccount?` | 直连源账户页顶栏（大标题/副标题）；**同步快照读，禁止网络 IO**，数据变化后调 `AppExtensions.notifyDirectAccountChanged()` |
| `refreshDirectAccount(game)` | 宿主请求刷新直连状态（异步，完成/失败后调 notify） |
| `requestDirectLogout(game, onResult)` | 真实登出：onResult(null)=成功，非 null=错误文案 |
| `directLastUpdate(game): Long` | 最近一次成功更新时间（epoch ms） |

### 展示类挂接点（全部插件可参与）

| 方法 | 说明 |
|---|---|
| `entryRequests(game): List<ExtEntry>` | **统一入口申请**：一次性申报全部入口，每条自带 `placement`（位置）+ `iconKey`（图标）+ id/title/summary/enabled |
| `onEntryClick(id, placement, game, detail)` | 统一点击回调（广播），`detail` 仅谱面详情位置非空（谱面上下文快照） |
| `extPageContent(id): (@Composable (ScrollBehavior) -> Unit)?` | 插件页内容，全屏自管；未知 id 返回 null |

> **旧接口已彻底移除**：`meEntries` / `toolboxEntries` / `chartDetailActions` 及各自
> `onXxx` 回调不再存在；宿主不再为任何位置预留专用挂接点，全部入口由插件统一申请、
> 宿主按 `placement` 分发渲染。插件必须实现 `entryRequests` 并在其中声明位置与图标。

#### 统一入口申请：位置 + 图标

```kotlin
override fun entryRequests(game: GameType): List<AppExtensions.ExtEntry> = listOf(
    AppExtensions.ExtEntry(
        id = "my.entry",
        title = "我的入口",
        summary = "一句话说明",
    ).apply {
        runCatching {
            iconKey = AppExtensions.ExtEntryIcons.CLOUD     // 申请的图标
            placement = AppExtensions.ExtEntryPlacement.ACCOUNT_TOOLBOX  // 申请的位置
        }
    },
)

override fun onEntryClick(id: String, placement: String, game: GameType,
                          detail: AppExtensions.ExtChartDetail?) {
    if (id != "my.entry") return
    // 自行接管后续流程
}
```

- `iconKey` / `placement` 都是 `ExtEntry` 的**类体可变属性**（默认空串），不是构造器
  参数——构造器签名稳定；赋值一律 `runCatching` 包裹（新插件打旧宿主时字段不存在也不会崩）。
- 位置 key 见 `AppExtensions.ExtEntryPlacement`：`ACCOUNT_SCORES`（账户·查分器）、
  `ACCOUNT_TOOLBOX`（账户·工具箱）、`CHART_DETAIL_OFFICIAL`（官方谱面详情）、
  `CHART_DETAIL_MAJDATA`（Majdata 自制谱详情）。空 / 未知位置不显示。
- 图标 key 见 `AppExtensions.ExtEntryIcons`（`SCAN` / `CLOUD` / `TUNE` / `LOCK` /
  `PLAYLIST` / `MUSIC` / `DOWNLOAD` / `UPDATE` / `INFO` / `SETTINGS` / `SEARCH` /
  `PLAY` / `CHARTS` / `FAVORITES` / `REFRESH` / `THEME`）。
  **未申请 / 空串 / 未知 key 一律回退默认插件图标**（Layers / 紫色），不会隐藏入口。
- 宿主侧图标映射集中在 `ui/icon/PluginEntryIcons.kt`，位置渲染集中在 `ui/common/PluginEntryRows.kt`。
- 插件管理页（设置 → 插件）会展示每个插件申请的入口位置；`summary` 即该页显示的插件说明，
  没有说明则显示为空。

### 其他

| 方法 | 说明 |
|---|---|
| `onExtensionAction(action, arg): String?` | 插件间通信桥的入口（见 §11）；参数/返回值均为字符串 |

## 6. 宿主服务 HostServices

经 `onHostReady` 注入。全部方法可选调用；**社区插件拿到的是只读裁剪版**，
发布/写入类方法静默 no-op。

> **超前曲（虚拟曲）隔离**：曲库的「超前曲」（国服未上线、由 dxrating 注入的虚拟曲，
> id ≥ 2_000_000）**不通过常规歌曲接口提供**——`songSearch` / `songById` / `songsFrom` /
> `songVersions` / `chartInfo` / `chartNotes` / `recordById` 一律只返回国服正式曲，
> 超前曲在这些接口里查不到也不参与成绩/定数。超前曲统一走独立的
> `advanceSongSearch` / `advanceSongById` 接口；当宿主「显示超前谱面信息」开关关闭时，
> 这两个接口恒返回空（等同于接口随之关闭）。

| 方法 | 说明 | 社区插件 |
|---|---|---|
| `songSearch(query, limit)` | 国服正式曲按标题检索（不含超前曲） | ✅ |
| `songById(songId)` | 按 id 取国服正式曲（超前曲 id 返回 null） | ✅ |
| `advanceSongSearch(query, limit)` | **超前曲独立查询接口**：仅超前曲；开关关闭返回空 | ✅ |
| `advanceSongById(songId)` | 按 id 取超前曲；开关关闭/非超前曲返回 null | ✅ |
| `chartInfo(songId, levelIndex)` | 谱面定数/等级标签（超前曲返回 null） | ✅ |
| `chartNotes(songId, levelIndex)` | 谱面物量（`weightedTotal` 已按 T+2H+3S+1Touch+5Break 加权；超前曲返回 null） | ✅ |
| `recordById(songId, levelIndex)` | 本地机台成绩（只读；超前曲返回 null） | ✅ |
| `songsFrom(from)` | 按「添加版本」取全量国服正式曲（不含超前曲） | ✅ |
| `songVersions()` | 全部「添加版本」去重列表（不含「超前谱面」分组） | ✅ |
| `publishRecords(records, nickname, historySourceKey)` | 发布外部成绩（走宿主落库/B50/账户状态管线） | ❌ no-op |
| `publishError(message)` | 外部通道失败上报 | ❌ no-op |
| `rawScoreSourceKey(game)` | 当前常规源持久化 key | ❌ null |
| `notificationsGranted / requestNotificationPermission` | 通知权限（Android 13+） | ✅ |
| `beginProgress / notifyProgress / endProgress` | 执行进度前台通知（后台保活） | ✅ |
| `toast(context, message)` | 宿主级轻提示 | ✅ |

## 7. 插件页面契约（Compose）

宿主渲染 `extPageContent(id)` 返回的 composable 时，按以下契约提供环境：

### 顶栏留白：`AppExtensions.LocalExtPageTopClearance`

Kiba 的铁律是**内容满高铺开、顶栏浮在内容之上**（玻璃取景需要内容延伸到顶栏下方）。
插件页必须用这个值给列表做顶部 `contentPadding`：

```kotlin
@Composable
fun MyPage(scrollBehavior: ScrollBehavior) {
    val clearance = AppExtensions.LocalExtPageTopClearance.current
        .takeIf { it != Dp.Unspecified }        // 旧宿主未 provide 时回落安全值
        ?: 96.dp
    LazyColumn(contentPadding = PaddingValues(top = clearance, bottom = …)) { … }
}
```

### 全屏沉浸页：`AppExtensions.extPageTopBarVisible`

需要全屏自管（如游玩 Canvas）的插件页置 `false`，宿主会为该插件页置空顶栏、
页面满屏；离开插件页时宿主自动复位为 `true`。

```kotlin
// 跨 dex 兼容：旧宿主（< 3.9.6）无此字段，必须反射访问并降级
val field = runCatching {
    AppExtensions::class.java.getField("extPageTopBarVisible")
}.getOrNull()
field?.set(null, false)   // 进入全屏页时
field?.set(null, true)    // 离开时（宿主兜底也会复位）
```

> ⚠️ **禁止静态引用该字段**——旧宿主 dex 里没有它，会直接 `NoSuchFieldError` 闪退。
> 参考插件里有封装好的 `HostTopBarContract` 可直接借用。

### 页面导航

```kotlin
AppExtensions.pageOpener?.invoke(pageId, title)  // 打开插件子页
AppExtensions.pageCloser?.invoke()               // 关闭当前插件页（可能为 null，需降级处理）
```

### 弹窗与通知

```kotlin
AppExtensions.hostDialog?.invoke(title, message)                     // 宿主级对话框
AppExtensions.notifyDirectAccountChanged()                           // 直连状态变化→刷新 UI
host.requestNotificationPermission(context) { granted -> … }         // 通知权限
host.beginProgress(context, "标题", "说明")                          // 前台服务进度通知
host.notifyProgress(context, "标题", "50/100", 50, 100)
host.endProgress(context)
```

## 8. 打包与签名

核心链路：**library 产物 jar → d8 转 dex → 与 plugin.xml 一起打 zip**。
参考插件的 `plugin/build.gradle.kts` 有完整可复用的 `packagePlugin` task，要点：

1. **只用本模块 classes**：从 AGP 9 的运行时 jar（`intermediates` 下
   `*-runtime.jar` / `classes.jar`）取本模块字节码——compileOnly 依赖不会进去；
2. **d8 转换**：`d8 --release --min-api 33 --lib <android.jar> --output <dir> classes.jar`
   （`android.jar` 在 SDK `platforms/` 下找编译目标平台）；
3. **打 zip**：`plugin.xml` + `classes.dex`（+ 可选 `lib/<abi>/`、`Readme.md`）；
4. **官方签名（可选）**：持有 EC P-256 PKCS#8 私钥时，对
   `id|version|entry|sha256(classes.dex)` 做 SHA256withECDSA，
   Base64 后填入 `plugin.xml` 的 `<signature>`——与宿主 `PluginLoader.verifyOfficial`
   校验口径一致；私钥经环境变量 `PLUGIN_SIGN_KEY`（base64）传入，未配置即社区插件。

```bash
./gradlew :plugin:packagePlugin
# 产物：plugin/build/plugin-dist/MyPlugin-1.0.0.zip
```

## 9. 兼容性铁律

Kiba 不为插件锁定大版本，遵守以下规则即可跨宿主版本加载：

1. **接口新增方法必须带默认实现**（这是宿主侧的义务）；
   **插件侧只覆写需要的方法**——不要 `@Suppress` 式全覆写，旧宿主/新宿主行为差异最小化。
2. **不要静态引用 core-host 里的 `val/var` 运行时对象**（如 `extPageTopBarVisible`）：
   它们是新版本宿主才有的 dex 字段，静态引用在旧宿主上必炸 `NoSuchFieldError`。
   需要时一律**反射访问 + 降级**（见 §7）。
3. **接口/data class 字段变更走「新增 + 默认值」**：直接引用新增字段前先反射判空。
4. **不要打入宿主已有的依赖**：全部 `compileOnly`。打进 dex 会导致双亲委派下
   同类双份、`ClassCastException` 或链接错乱。
5. **入口类必须有无参构造**；构造期不要做重活（放 `onApplicationInit`）。
6. **挂接点回调可能发生在任意线程**：回调里 UI 相关的事自行切主线程；
   `suspend` 能力（HostServices 查询）都是挂起安全的，不要阻塞调用线程。
7. **异常安全**：宿主对所有插件回调做了 `runCatching` 兜底，单次回调抛异常不会杀 App，
   但**未捕获的运行时崩溃**会被宿主判定为插件触发并**自动禁用**该插件（见 §10）——
   插件应自己兜住关键路径。

## 10. 崩溃兜底与生命周期

- 宿主有全局未捕获异常处理器（PluginCrashGuard）：崩溃现场按**栈帧类由哪个插件的
  ClassLoader 定义**做归属，判定为插件触发后立即摘除注册表、持久禁用；
- 下次启动弹窗提示「插件 X 异常已自动禁用」，禁用集保留，用户手动重新启用成功时解除；
- 因此：插件自身的关键路径（init、线程回调、IO）请自行 try-catch——
  抛到宿主兜底的成本是被用户侧自动禁用。

## 11. 插件间通信

不同插件处于不同 DexClassLoader，编译期互不可见，通信走**字符串协议桥**：

```kotlin
// 发起方（官方签名插件才能被寻址，发起侧不限制）
val resp: String? = AppExtensions.extensionAction(targetId, "get.session", "…")

// 响应方（Provider 覆写）
override fun onExtensionAction(action: String, arg: String): String? = when (action) {
    "get.session" -> mySessionJson(arg)
    else -> null   // null = 不支持该动作
}
```

- 参数与返回值均为字符串（推荐 JSON），避免类级依赖；
- 目标插件不存在 / 是社区插件 / 未响应该动作 → 返回 null，调用方自行降级。

---

## FAQ

**Q：插件装不上，报「入口类无法加载/初始化失败」？**
入口类名与 `plugin.xml` 的 `<entry>` 不一致；或 dex 里打入了宿主依赖（R8 改名/双份类
导致解析失败）；或 compileOnly 版本与宿主差异过大。对照 §4.1/§9 排查。

**Q：插件页内容顶进了顶栏？**
没用 `LocalExtPageTopClearance` 做顶部留白，或读到了 `Dp.Unspecified` 没回落（§7）。

**Q：开关关不上 / 每次启动又是开着的？**
`pluginEnabled()` 必须基于自己的持久化状态；`onPluginDisabled` 必须停用并落盘（§4.2）。

**Q：成绩源选项不出现？**
数据流挂接点仅官方签名插件参与（§3）。

**Q：更新插件后数据丢了？**
插件持久化数据放 shared_prefs/自己的文件目录（不要写在安装目录里），
覆盖升级会替换代码目录但保留数据目录。
