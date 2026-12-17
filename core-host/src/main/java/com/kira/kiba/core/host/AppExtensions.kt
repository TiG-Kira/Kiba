package com.kira.kiba.core.host

import android.app.Application
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.ScoreSource
import top.yukonga.miuix.kmp.basic.ScrollBehavior

/**
 * 插件宿主（公共契约层，纯接口无实现）。
 *
 * 设计目标：为**运行时动态加载的插件**（zip 包 + dex，见 PluginLoader）提供一组
 * 完全中性的挂接点。第三方开发者实现 [Provider] 并打包为插件即可接入。
 *
 * 铁律：
 * - 本文件与各挂接点**不得出现任何具体功能语义**——宿主只知道「有没有插件注册进来」，
 *   不知道插件会做什么；没有插件注册时所有入口返回空/否/false，应用行为与不装时完全一致。
 * - **信任分级**：官方签名的插件（trusted=true，由安装时的签名校验决定）开放全部挂接点
 *   与完整 [HostServices]；非官方插件走防范路径——数据流类挂接点（成绩源 / 刷新接管 /
 *   常规源遮蔽）一概不参与，[HostServices] 只注入只读裁剪版（发布类方法静默 no-op）。
 * - 插件通过 [Provider.onHostReady] 接收宿主服务注入；本对象**不公开**宿主服务实例，
 *   插件不得绕过注入路径获取完整服务。
 * - 注册时机：宿主在 Application.onCreate（PluginLoader 批量加载）与插件导入时调用
 *   [register]，注册过程内同步回调 [Provider.onApplicationInit] 与 [Provider.onHostReady]。
 * - 宿主内置实现（曲库检索 / 成绩发布等）由 app 模块的 `HostDefaults` 装配，本层不含实现。
 */
object AppExtensions {

    // ==================== 插件页布局契约（宿主 → 插件 单向供给） ====================

    /**
     * 宿主当前页面的顶栏遮挡量（topBar 实测高度，含塌缩联动）。
     *
     * Kiba 守则：内容满高铺开、顶栏浮在内容之上（玻璃取景需要内容延伸到顶栏下方），
     * 页面必须自己用这个值做列表 contentPadding 顶部留白——插件页照做才能「不顶进
     * topbar」。宿主在渲染插件页（[extPageContent] 的返回值）时 provide 实测值；
     * 插件页脚手架读取它，取不到（宿主未 provide / 旧宿主）时回落各自的安全值。
     *
     * 定义在 core-host 的意义：宿主与插件分属不同 classloader，但 core-host 类走
     * 双亲委派由宿主提供——这个对象是同一个实例，CompositionLocal 才能跨层传递。
     */
    val LocalExtPageTopClearance = staticCompositionLocalOf { Dp.Unspecified }

    /**
     * 插件页请求宿主顶栏可见性（插件写 / 宿主读，双向契约）。
     *
     * - 默认 true：宿主渲染可折叠 KibaTopBar，插件页按 [LocalExtPageTopClearance] 留白；
     * - false：全屏沉浸页（如游玩 Canvas）请求宿主为 ExtPage 置空顶栏、页面满屏自管，
     *   避免「透明展开态顶栏 + 不折叠内容」导致的内容穿透。
     *
     * core-host 走双亲委派由宿主提供，插件写 / 宿主读的是同一个 State 实例，写入触发
     * 宿主重组；宿主在 ExtPage 销毁时复位为 true，避免残留到下一个插件页。
     *
     * 跨 dex 兼容：旧宿主（< 3.9.6）无此字段，插件必须经反射访问并降级（见插件侧
     * HostTopBarContract）——禁止直接静态引用本字段，否则旧宿主 NoSuchFieldError。
     */
    val extPageTopBarVisible = androidx.compose.runtime.mutableStateOf(true)

    // ==================== 数据传输对象（宿主 ↔ 插件 的中性 DTO） ====================

    /** 成绩条目（与本地 Room record 表字段一一对应，便于宿主直接落库）。 */
    data class ExtRecord(
        val songId: Int,
        val title: String,
        val levelIndex: Int,
        val level: String,
        val ds: Double,
        val dxScore: Int,
        val fc: String,
        val fs: String,
        val achievements: Double,
        val ra: Int,
        val rate: String,
        val type: String,
    )

    /** 曲库检索结果（song_data 表投影）。 */
    data class ExtSong(
        val id: Int,
        val title: String,
        val artist: String,
        val isNew: Boolean,
        val type: String,
        val genre: String,
    )

    /** 谱面信息（chart 表投影：定数 / 等级标签）。 */
    data class ExtChartInfo(
        val songId: Int,
        val levelIndex: Int,
        val ds: Double,
        val level: String,
    )

    /**
     * 谱面物量（chart 表投影：各类 note 数量）。
     * 插件成绩写入时按物量合成判定分布，使达成率 / DX 分 / 判定计数相互自洽。
     */
    data class ExtChartNotes(
        val songId: Int,
        val levelIndex: Int,
        val tap: Int,
        val hold: Int,
        val slide: Int,
        val touch: Int,
        val breakCount: Int,
    ) {
        /** 补正总物量：TAP + 2×HOLD + 3×SLIDE + 1×TOUCH + 5×BREAK（TOUCH 与 TAP 同权重）。 */
        val weightedTotal: Int get() = tap + 2 * hold + 3 * slide + touch + 5 * breakCount
    }

    /** 插件元信息（设置页「插件管理」列表展示用）。 */
    data class PluginInfo(
        val id: String,
        val name: String,
        val version: String,
        val summary: String,
        /** 官方签名插件 = true（由宿主安装时的签名校验决定，插件自行填的值会被忽略）。 */
        val trusted: Boolean = false,
    )

    /**
     * 谱面详情页的来源分类（宿主页面分类的中性枚举，不含具体功能语义）。
     * OFFICIAL = 本地曲库谱面（songId / levelIndex 有效）；
     * MAJDATA = Majdata 自制谱（chartKey 有效，songId / levelIndex 无意义）。
     */
    enum class ExtChartOrigin { OFFICIAL, MAJDATA }

    /**
     * 谱面详情页上下文快照（点击动作按钮时传给插件的中性 DTO）。
     * 字段按来源分类取值：OFFICIAL 填 songId / levelIndex，MAJDATA 填 chartKey。
     */
    data class ExtChartDetail(
        val origin: ExtChartOrigin,
        /** OFFICIAL：本地曲库歌曲 id；MAJDATA：-1。 */
        val songId: Int,
        /** OFFICIAL：难度序号（0=MASTER, 1=EXP …以宿主曲库为准）；MAJDATA：-1。 */
        val levelIndex: Int,
        /** 外部源谱面标识（MAJDATA：chartId）；OFFICIAL 为空串。 */
        val chartKey: String,
        /** 展示用：曲名。 */
        val title: String,
        /** 展示用：曲师 / 投稿者。 */
        val artist: String,
        /** 展示用：等级标签（如 "13+"；无则空串）。 */
        val level: String,
        /** 展示用：谱面定数（无则 0.0）。 */
        val ds: Double,
    )

    interface Provider {
        /** 注册完成后由宿主回调（SpUtil / DB 均已就绪）。 */
        fun onApplicationInit(app: Application) {}

        /**
         * 宿主服务注入。trusted 插件收到完整服务；非官方插件收到只读裁剪版
         * （发布类方法静默 no-op）。插件应保存该引用，之后经它调用宿主能力。
         */
        fun onHostReady(host: HostServices) {}

        /** 插件元信息（设置页「插件管理」）。返回 null 表示不参与插件管理列表。 */
        fun pluginInfo(): PluginInfo? = null

        /** 插件当前是否已启用（启用态由插件自行持久化与复验）。 */
        fun pluginEnabled(): Boolean = false

        /**
         * 用户请求启用插件。插件应**立即**执行自身验证逻辑（激活 / 环境 / 完整性）：
         * 通过则自行持久化启用态并返回 true；拒绝则返回 false（宿主保持关闭），
         * 插件可自行打开验证页面引导用户完成验证。
         * 宿主允许插件拒绝启用——关闭与否最终由插件说了算。
         */
        fun onPluginEnableRequested(context: Context): Boolean = false

        /** 用户关闭插件：插件停用自身全部能力并持久化停用态。 */
        fun onPluginDisabled(context: Context) {}

        /** 额外的成绩源选项（追加在 [ScoreSource.entries] 之后）。未授权返回空列表。 */
        fun extraScoreSources(game: GameType): List<ExtSource> = emptyList()

        /** 当前生效的额外成绩源；null 表示无（常规源生效）。 */
        fun activeExtraSource(game: GameType): ExtSource? = null

        /** 用户在源选择器里选了本插件的第 [index] 个额外源。 */
        fun onExtraSourcePicked(game: GameType, index: Int) {}

        /** 用户选回了常规源（扩展源被切出，插件应停用自身的替代模式）。 */
        fun onRegularSourcePicked(game: GameType) {}

        /**
         * 常规源 UI 是否被额外源遮蔽（为 true 时账户页隐藏常规源的登录 / 更新入口）。
         */
        fun regularSourceMasked(game: GameType): Boolean = false

        /**
         * 成绩刷新分发：返回 true 表示本游戏的成绩刷新由本插件接管（宿主跳过自身逻辑）。
         */
        fun consumeRecordsRefresh(game: GameType): Boolean = false

        /**
         * 统一入口申请（展示类挂接点的唯一出口，全部插件可参与）。
         *
         * 插件在这里一次性申报**全部**入口，每条 [ExtEntry] 自带：
         * - [ExtEntry.placement]：申请的位置（[ExtEntryPlacement] 四类之一）；
         * - [ExtEntry.iconKey]：申请的图标（[ExtEntryIcons] 之一，缺省回退默认插件图标）；
         * - id / title / summary / enabled：条目固有属性。
         *
         * 宿主不再为任何页面预留专用挂接点：聚合后按 placement 分发到对应位置渲染，
         * 插件不感知宿主页面的实现细节。带默认实现（跨 dex 二进制兼容铁律）——
         * 未适配的旧插件返回空列表，不显示入口但不会被卸载。
         */
        fun entryRequests(game: GameType): List<ExtEntry> = emptyList()

        /**
         * 统一入口点击（广播给全部插件，由插件自行判断 id 归属）。
         *
         * [placement] 为申请时的位置；谱面详情位置额外带 [detail] 上下文快照
         * （其余位置为 null）。插件按 id + placement 自行接管后续流程。
         * 带默认实现（跨 dex 二进制兼容铁律）。
         */
        fun onEntryClick(id: String, placement: String, game: GameType, detail: ExtChartDetail? = null) {}

        /**
         * 插件页面内容。[ExtPage(id)] 渲染时回调；返回 null（未授权 / 未知 id）时
         * 宿主渲染空占位。返回的 composable 由插件全屏自管（含顶栏返回行为）。
         */
        fun extPageContent(id: String): (@Composable (ScrollBehavior) -> Unit)? = null

        /**
         * 插件间通信桥：其他插件向本插件发起的一次同步动作请求。
         * 动作用字符串路由（action），参数与返回值均为字符串——不同插件处于
         * 不同 DexClassLoader，编译期互不可见，字符串协议避免类级依赖。
         * 返回 null = 不支持该动作 / 不响应。带默认实现（跨 dex 兼容铁律）。
         */
        fun onExtensionAction(action: String, arg: String): String? = null

        /**
         * 直连源账户页顶栏状态（舞萌成绩源为本插件的扩展源时，账户页大标题 / 副标题
         * 由此提供）。返回 null = 不覆盖默认展示（宿主昵称 / 「当前登录：xx查分器」）。
         *
         * 实现要求：**同步快照读**（组合期安全，禁止网络 IO）；动态数据由插件缓存，
         * 变化后调用 [AppExtensions.notifyDirectAccountChanged] 推送 UI 刷新。
         */
        fun directAccountState(game: GameType): ExtDirectAccount? = null

        /**
         * 宿主请求刷新直连账户状态（昵称 / 登录态）。异步执行，完成后插件应调用
         * [AppExtensions.notifyDirectAccountChanged]；失败静默（保留旧缓存值）。
         */
        fun refreshDirectAccount(game: GameType) {}

        /**
         * 请求退出直连账户（真实登出：向服务器发送登出请求并清除本机凭据）。
         * 本地已同步的查分器数据与成绩**不受影响**。
         *
         * @param onResult 完成回调（可能来自任意线程，宿主自行切主线程）：
         *   null = 成功；非 null = 错误文案
         */
        fun requestDirectLogout(game: GameType, onResult: (String?) -> Unit) {}

        /**
         * 直连源最近一次成功更新数据的时间（epoch ms；0 = 从未更新或旧版插件未提供）。
         * Best 50 页「上次更新」提示用。带默认实现——旧版插件不改此方法也能被加载
         * （跨 dex 二进制兼容铁律：接口新增方法必须带默认实现）。
         */
        fun directLastUpdate(game: GameType): Long = 0L
    }

    /**
     * 直连源账户页顶栏状态（[Provider.directAccountState] 的返回值）。
     */
    data class ExtDirectAccount(
        /** 大标题：机台昵称（未取到时为空串，宿主回落「账户」）。 */
        val title: String,
        /** 副标题：直连登录态描述。 */
        val subtitle: String,
    )

    data class ExtSource(
        val key: String,
        val label: String,
        val summary: String,
    )

    data class ExtEntry(
        val id: String,
        val title: String,
        val summary: String,
        /** false = 入口置灰不可点（实现方按需说明原因）。 */
        val enabled: Boolean = true,
    ) {
        /**
         * 插件申请的入口图标 key（[ExtEntryIcons] 中的常量；空串 / 未知 key = 宿主回退默认插件图标）。
         *
         * 跨 dex 铁律：**不作为构造器参数、不放进 data class 主构造**——改构造器签名会让
         * 已安装的旧版插件 dex 在 `<init>(String,String,String,boolean)` 上 NoSuchMethodError。
         * 这里用类体可变属性（默认值空串）：旧插件不赋值 → 宿主读空串 → 默认图标；
         * 新插件构造后 `apply { iconKey = ExtEntryIcons.CLOUD }` 赋值即可。
         * 字段与存取器随 `AppExtensions$*` 的 R8 外科 keep 一起保留。
         */
        var iconKey: String = ""

        /**
         * 插件申请的入口位置（[ExtEntryPlacement] 中的常量；空串 / 未知值 = 宿主不显示）。
         *
         * 与 [iconKey] 同样放在类体：旧插件构造签名 `<init>(String,String,String,boolean)` 不变。
         * 宿主按本字段把入口分发到对应页面/分组，不再为任何位置预留专用挂接点。
         */
        var placement: String = ""
    }

    /**
     * 插件入口位置库：**只传字符串 key**，宿主按 key 决定把入口渲染到哪个页面/分组。
     * 全部 `const val` 编译期内联，旧宿主加载新插件不因缺类报错；新位置可向后追加。
     */
    object ExtEntryPlacement {
        /** 账户页「查分器」分组。 */
        const val ACCOUNT_SCORES = "account_scores"

        /** 账户页「工具」分组（其它工具卡）。 */
        const val ACCOUNT_TOOLBOX = "account_toolbox"

        /** 谱面详情页（本地曲库官方谱）。 */
        const val CHART_DETAIL_OFFICIAL = "chart_detail_official"

        /** 谱面详情页（Majdata 自制谱）。 */
        const val CHART_DETAIL_MAJDATA = "chart_detail_majdata"
    }

    /**
     * 插件入口图标库：**只有 key 字符串过 dex 边界**，真实 ImageVector / 语义色由宿主
     * （app 模块 `PluginEntryIcons`）统一提供——插件不携带、也不引用任何图标资源。
     *
     * 全部为 `const val`（编译期内联到插件 dex），旧宿主加载新插件时也不会因缺类报错。
     * 未列出的 key 由宿主回退默认插件图标，故新 key 可向后附加而不破坏旧宿主。
     */
    object ExtEntryIcons {
        const val SCAN = "scan"
        const val CLOUD = "cloud"
        const val TUNE = "tune"
        const val LOCK = "lock"
        const val PLAYLIST = "playlist"
        const val MUSIC = "music"
        const val DOWNLOAD = "download"
        const val UPDATE = "update"
        const val INFO = "info"
        const val SETTINGS = "settings"
        const val SEARCH = "search"
        const val PLAY = "play"
        const val CHARTS = "charts"
        const val FAVORITES = "favorites"
        const val REFRESH = "refresh"
        const val THEME = "theme"
    }

    // ==================== 宿主能力（应用 → 插件 单向供给） ====================

    /** 宿主向插件开放的通用能力（全部可选，未设置即不可用）。 */
    interface HostServices {
        /**
         * 曲库按标题检索（score 查询用）。**仅国服正式曲**：
         * 超前曲（虚拟曲，id ≥ 2_000_000）不在此接口返回——统一走 [advanceSongSearch]。
         */
        suspend fun songSearch(query: String, limit: Int = 50): List<ExtSong> = emptyList()

        /**
         * 按 id 取歌曲；null 表示不存在。
         * **仅国服正式曲**：传入超前曲虚拟 id 返回 null，请用 [advanceSongById]。
         */
        suspend fun songById(songId: Int): ExtSong? = null

        /**
         * 超前曲（虚拟曲）按标题检索——超前曲的**独立查询接口**。
         *
         * - 仅当宿主「显示超前谱面信息」开关打开时有数据；关闭时恒返回空列表；
         * - 只返回超前曲，不含国服正式曲（正式曲请用 [songSearch]）；
         * - 带默认实现（跨 dex 二进制兼容铁律）。
         */
        suspend fun advanceSongSearch(query: String, limit: Int = 50): List<ExtSong> = emptyList()

        /**
         * 按 id 取超前曲（虚拟曲）；非超前曲 / 开关关闭 / 不存在均返回 null。
         * 带默认实现（跨 dex 二进制兼容铁律）。
         */
        suspend fun advanceSongById(songId: Int): ExtSong? = null

        /**
         * 按 (songId, levelIndex) 取谱面定数 / 等级标签；null 表示无此谱面。
         * 超前曲虚拟 id 一律返回 null（超前曲不参与成绩 / 定数查询）。
         */
        suspend fun chartInfo(songId: Int, levelIndex: Int): ExtChartInfo? = null

        /**
         * 按 (songId, levelIndex) 取谱面物量（各类 note 数量）；null 表示无数据。
         * 超前曲虚拟 id 一律返回 null（超前曲不参与成绩 / 物量查询）。
         * 带默认实现——旧版插件不改此方法也能被加载（跨 dex 二进制兼容铁律）。
         */
        suspend fun chartNotes(songId: Int, levelIndex: Int): ExtChartNotes? = null

        /**
         * 按「添加版本」（song_data.from）取全量歌曲（插件一键下埋按版本批量
         * 生成任务用）。**仅国服正式曲**：不含超前曲（虚拟曲）；
         * 空列表 = 宿主不支持（旧版本宿主）或该版本无歌曲。
         * 带默认实现——旧版插件不改此方法也能被加载（跨 dex 二进制兼容铁律）。
         */
        suspend fun songsFrom(from: String): List<ExtSong> = emptyList()

        /**
         * 按 (songId, levelIndex) 取本地机台成绩（只读，第三方游玩器确认页展示用）。
         * **仅国服正式曲**：超前曲虚拟 id 一律返回 null（超前曲不参与成绩查询）。
         * null = 无成绩 / 无此谱面。带默认实现（跨 dex 二进制兼容铁律）。
         */
        suspend fun recordById(songId: Int, levelIndex: Int): ExtRecord? = null

        /**
         * 曲库全部「添加版本」去重列表（一键下埋的版本选择器数据源）。
         * **不含超前曲分组「超前谱面」**。
         * 空列表 = 宿主不支持（旧版本宿主）。带默认实现（跨 dex 二进制兼容铁律）。
         */
        suspend fun songVersions(): List<String> = emptyList()

        /**
         * 发布外部成绩（宿主实现：走与常规源相同的落库 / B50 / 账户状态管线）。
         * 仅官方签名插件可用；非官方注入实例上此方法静默 no-op。
         * @param historySourceKey Rating 历史分桶的源 key（null 不记历史）
         */
        suspend fun publishRecords(
            records: List<ExtRecord>,
            nickname: String,
            historySourceKey: String? = null,
        ) {
        }

        /** 外部通道失败上报（宿主实现：只更新账户状态错误文案）。仅官方插件可用。 */
        fun publishError(message: String) {}

        /** 当前常规成绩源的持久化 key（扩展源切换前记录用）；null 表示不可用。 */
        fun rawScoreSourceKey(game: GameType): String? = null

        // ==================== 执行进度通知（Android LiveUpdate 通知） ====================
        //
        // 插件长任务（批量执行等）的进度通知与后台保活：宿主拉起 specialUse 前台服务
        // 承载常驻进度通知（进程优先级抬升，页面返回 / 退后台执行不中断）。
        // Android 13+ 通知是运行时权限，由宿主负责请求；权限缺失时宿主降级为
        // 普通通知（IMPORTANCE_LOW 静默），执行本身不受影响。
        // 全部带默认实现——旧版宿主 no-op / 回调 true（跨 dex 二进制兼容铁律）。

        /** 通知权限是否已授予（Android 13+ 运行时权限；SDK < 33 恒 true）。 */
        fun notificationsGranted(context: Context): Boolean = true

        /**
         * 请求通知权限（宿主弹系统运行时权限对话框；SDK < 33 立即回调 true）。
         * 回调可能在任意线程发出（false = 未授予 / 旧版宿主）。
         */
        fun requestNotificationPermission(context: Context, onResult: (Boolean) -> Unit) {
            onResult(true)
        }

        /** 执行开始：拉起前台服务承载常驻进度通知（后台执行保活）。 */
        fun beginProgress(context: Context, title: String, text: String) {}

        /** 更新进度通知（服务未在跑时降级为普通通知）。 */
        fun notifyProgress(
            context: Context,
            title: String,
            text: String,
            progress: Int,
            max: Int,
        ) {
        }

        /** 执行收尾：撤除前台服务与通知。 */
        fun endProgress(context: Context) {}

        /**
         * 打开 Kiba 原生歌曲详情页（按本地曲库 songId）。
         *
         * 典型用途：外部插件展示曲目列表时，点击曲目直接跳进 Kiba 的歌曲详情。
         * 宿主在 KibaMainScreen 装配 [songDetailOpener]，走与曲库点击相同的 pushPage 路由；
         * 未装配（旧版宿主 / 子页未挂载）时静默 no-op，调用方应先用 songById 确认存在。
         * 带默认实现（跨 dex 二进制兼容铁律）。
         */
        fun openSongDetail(songId: Int) {
            AppExtensions.songDetailOpener?.invoke(songId)
        }

        /** 宿主级轻提示。 */
        fun toast(context: Context, message: String) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 只读裁剪版宿主服务（注入给非官方签名插件）：
     * 只读查询与提示原样透传，发布 / 写入类方法全部静默 no-op。
     */
    private class SafeHostServices(private val base: HostServices?) : HostServices {
        override suspend fun songSearch(query: String, limit: Int): List<ExtSong> =
            base?.songSearch(query, limit) ?: emptyList()

        override suspend fun songById(songId: Int): ExtSong? = base?.songById(songId)

        override suspend fun advanceSongSearch(query: String, limit: Int): List<ExtSong> =
            base?.advanceSongSearch(query, limit) ?: emptyList()

        override suspend fun advanceSongById(songId: Int): ExtSong? = base?.advanceSongById(songId)

        override suspend fun chartInfo(songId: Int, levelIndex: Int): AppExtensions.ExtChartInfo? =
            base?.chartInfo(songId, levelIndex)

        override suspend fun chartNotes(songId: Int, levelIndex: Int): AppExtensions.ExtChartNotes? =
            base?.chartNotes(songId, levelIndex)

        override suspend fun recordById(songId: Int, levelIndex: Int): AppExtensions.ExtRecord? =
            base?.recordById(songId, levelIndex)

        override suspend fun publishRecords(
            records: List<ExtRecord>,
            nickname: String,
            historySourceKey: String?,
        ) {
            // 非官方插件：发布类能力禁用（静默 no-op）
        }

        override fun publishError(message: String) {
            // 非官方插件：禁用
        }

        override fun rawScoreSourceKey(game: GameType): String? = null
    }

    /** 完整宿主服务（HostDefaults 装配；仅注入给官方签名插件）。宿主装配入口 [attachHost]。 */
    @Volatile
    private var fullHost: HostServices? = null

    /** 宿主（app 模块 HostDefaults）装配完整服务；注册插件时按信任级别分发。 */
    fun attachHost(services: HostServices) {
        if (fullHost == null) fullHost = services
    }

    /** 页面导航：插件请求打开插件子页（宿主自行映射到内部路由）。 */
    @Volatile
    var pageOpener: ((id: String, title: String) -> Unit)? = null

    /**
     * 页面导航：插件请求关闭当前插件页（回到进入前的宿主页面）。
     * 宿主在渲染插件页期间注册 popPage，页面销毁时注销；
     * 未注册（页面不在前台）时为 null，插件应自行降级处理。
     */
    @Volatile
    var pageCloser: (() -> Unit)? = null

    /**
     * 页面导航：插件请求打开 Kiba 原生的歌曲详情页（曲库 id）。
     * 宿主在 KibaMainScreen 装配，映射到 pushPage(KibaSubPage.SongDetail)；
     * 未装配（旧版宿主）时为 null，[HostServices.openSongDetail] 静默 no-op。
     */
    @Volatile
    var songDetailOpener: ((songId: Int) -> Unit)? = null

    /** 宿主级对话框（插件在非 UI 场景请求弹窗，如刷新失败引导）。 */
    @Volatile
    var hostDialog: ((title: String, message: String) -> Unit)? = null

    /**
     * 通知权限请求器（宿主 UI 注册：持有 Activity 与权限 launcher）。
     * @param onResult 是否授予（可能在任意线程回调）。未注册时立即回调 false。
     */
    @Volatile
    var notificationPermissionRequester: ((onResult: (Boolean) -> Unit) -> Unit)? = null

    /** 进行中的权限请求回调（宿主 launcher 收到结果后回填；请求器 lambda 写入）。 */
    @Volatile
    var pendingNotificationPermitResult: ((Boolean) -> Unit)? = null

    // ==================== 插件注册表 ====================

    private class Entry(val provider: Provider, val id: String, val trusted: Boolean)

    @Volatile
    private var entries: List<Entry> = emptyList()

    /**
     * 注册插件（注册过程内同步回调 onApplicationInit 与 onHostReady）。
     * 同 id 已注册时先移除旧条目（覆盖安装）。
     *
     * @param trusted 官方签名插件 = true（由 PluginLoader 安装时验签决定）
     */
    fun register(p: Provider, app: Application, trusted: Boolean) {
        appContext = app
        // 先初始化再取元信息：插件的 pluginInfo() 可能依赖 onApplicationInit
        // 注入的上下文（取反了会 NPE → id 兜底成类名，与后续按 id 路由错位）
        runCatching { p.onApplicationInit(app) }
        val id = runCatching { p.pluginInfo()?.id }.getOrNull() ?: p.javaClass.name
        entries = entries.filterNot { it.id == id } + Entry(p, id, trusted)
        val host = if (trusted) (fullHost ?: SafeHostServices(null)) else SafeHostServices(fullHost)
        runCatching { p.onHostReady(host) }
    }

    /** 注销插件（卸载时调用）。 */
    fun unregister(id: String) {
        entries = entries.filterNot { it.id == id }
    }

    // ==================== 插件崩溃兜底 ====================

    @Volatile
    private var appContext: Context? = null

    private const val SP_FILE = "kiba_plugin_host"
    private const val SP_KEY_CRASHED = "crashed_plugin_id"
    private const val SP_KEY_DISABLED = "disabled_plugin_ids"

    /** 宿主侧持久禁用的插件 id（崩溃兜底写入；用户手动启用成功时移除）。 */
    @Volatile
    private var disabledIds: Set<String> = emptySet()

    /** 启动时从 SP 恢复宿主侧禁用集（KibaApplication 在 loadInstalled 前调用）。 */
    fun restoreDisabledIds(context: Context) {
        disabledIds = context.getSharedPreferences(SP_FILE, Context.MODE_PRIVATE)
            .getStringSet(SP_KEY_DISABLED, emptySet())?.toSet() ?: emptySet()
    }

    private fun persistDisabled() {
        appContext?.getSharedPreferences(SP_FILE, Context.MODE_PRIVATE)
            ?.edit()?.putStringSet(SP_KEY_DISABLED, disabledIds)?.apply()
    }

    /** 挂接点聚合用：排除宿主侧禁用（崩溃兜底）后的存活插件。 */
    private fun activeEntries(): List<Entry> = entries.filterNot { it.id in disabledIds }

    /**
     * 插件崩溃兜底：记录崩溃（下次启动弹窗提示）+ 宿主侧持久禁用 + 立即摘除注册表。
     * 由 PluginCrashGuard（全局未捕获异常处理器）在崩溃现场调用。
     */
    fun markPluginCrashed(id: String) {
        disabledIds = disabledIds + id
        appContext?.getSharedPreferences(SP_FILE, Context.MODE_PRIVATE)?.edit()
            ?.putString(SP_KEY_CRASHED, id)
            ?.putStringSet(SP_KEY_DISABLED, disabledIds)?.apply()
        entries = entries.filterNot { it.id == id }
    }

    /**
     * 取走（并清除）崩溃记录；启动后由弹窗层调用——展示「插件 X 异常已自动禁用」，
     * 禁用集本身保留，用户手动重新启用时移除。
     */
    fun consumeCrashedPlugin(): String? =
        appContext?.getSharedPreferences(SP_FILE, Context.MODE_PRIVATE)
            ?.getString(SP_KEY_CRASHED, null)
            ?.also { appContext?.getSharedPreferences(SP_FILE, Context.MODE_PRIVATE)?.edit()?.remove(SP_KEY_CRASHED)?.apply() }
            ?.takeIf { it.isNotBlank() }

    /** 插件名（崩溃弹窗展示用；未注册时回退 id）。 */
    fun pluginDisplayName(id: String): String =
        entries.firstOrNull { it.id == id }?.let { e ->
            runCatching { e.provider.pluginInfo()?.name }.getOrNull()
        } ?: id

    private fun trustedEntries(): List<Entry> = entries.filter { it.trusted }

    // ==================== 挂接点（应用代码调用） ====================

    /** 全部已注册插件的元信息（id 以注册时记录的 Entry.id 为准；trusted 由宿主按验签结果覆盖）。 */
    fun pluginInfos(): List<PluginInfo> = entries.mapNotNull { e ->
        runCatching {
            e.provider.pluginInfo()?.copy(id = e.id, trusted = e.trusted)
        }.getOrNull()
    }

    /**
     * 指定插件在统一入口申请里申报的所有位置 key（去重）。
     * 插件管理页据此展示「申请的入口位置」；未申请 / 旧插件返回空列表。
     * 只问目标插件一次，避免广播式遍历（与 pluginInfos 的 id 口径一致）。
     */
    fun entryPlacementsOf(pluginId: String, game: GameType): List<String> {
        val e = byId(pluginId) ?: return emptyList()
        return runCatching { e.provider.entryRequests(game) }
            .getOrDefault(emptyList())
            .map { it.placement }
            .filter { it.isNotBlank() }
            .distinct()
    }

    /** 指定插件是否已启用（宿主侧崩溃禁用集优先；再实时复验插件自报状态）。 */
    fun pluginEnabled(id: String): Boolean {
        if (id in disabledIds) return false
        return byId(id)?.let { e ->
            runCatching { e.provider.pluginEnabled() }.getOrDefault(false)
        } ?: false
    }

    /**
     * 用户请求启用指定插件；返回 false 表示插件拒绝（宿主保持关闭，
     * 插件可能已自行打开验证页面）。
     */
    fun onPluginEnableRequested(id: String, context: Context): Boolean {
        val e = byId(id)
        android.util.Log.d("KibaExt", "enable routing id=$id provider=${if (e == null) "MISSING" else e.provider.javaClass.simpleName}")
        if (e == null) return false
        val ok = runCatching { e.provider.onPluginEnableRequested(context) }
            .onFailure { android.util.Log.w("KibaExt", "provider enable threw", it) }
            .getOrDefault(false)
        if (ok) {
            // 用户手动重新启用成功 → 移出崩溃兜底禁用集
            if (id in disabledIds) {
                disabledIds = disabledIds - id
                persistDisabled()
            }
        }
        return ok
    }

    /** 用户关闭指定插件。 */
    fun onPluginDisabled(id: String, context: Context) {
        byId(id)?.let { e -> runCatching { e.provider.onPluginDisabled(context) } }
    }

    /** 额外成绩源聚合（仅官方插件参与；非官方插件不进入数据流）。 */
    fun extraScoreSources(game: GameType): List<ExtSource> =
        trustedEntries().fold(emptyList()) { acc, e ->
            acc + (runCatching { e.provider.extraScoreSources(game) }.getOrDefault(emptyList()))
        }

    fun activeExtraSource(game: GameType): ExtSource? =
        trustedEntries().firstNotNullOfOrNull { e ->
            runCatching { e.provider.activeExtraSource(game) }.getOrNull()
        }

    fun onExtraSourcePicked(game: GameType, index: Int) {
        var remaining = index
        for (e in trustedEntries()) {
            val size = runCatching { e.provider.extraScoreSources(game) }.getOrDefault(emptyList()).size
            if (remaining < size) {
                runCatching { e.provider.onExtraSourcePicked(game, remaining) }
                return
            }
            remaining -= size
        }
    }

    fun onRegularSourcePicked(game: GameType) {
        trustedEntries().forEach { e ->
            runCatching { e.provider.onRegularSourcePicked(game) }
        }
    }

    fun regularSourceMasked(game: GameType): Boolean =
        trustedEntries().any { e -> runCatching { e.provider.regularSourceMasked(game) }.getOrDefault(false) }

    fun consumeRecordsRefresh(game: GameType): Boolean =
        trustedEntries().any { e ->
            runCatching { e.provider.consumeRecordsRefresh(game) }.getOrDefault(false)
        }

    /**
     * 统一入口申请聚合（唯一展示类入口来源）：全部插件一次性申报，宿主按 placement 分发。
     * 单条申请抛错不影响其它插件 / 其它位置；未申请位置的旧插件在此返回空。
     */
    fun entryRequests(game: GameType): List<ExtEntry> =
        activeEntries().fold(emptyList()) { acc, e ->
            acc + (runCatching { e.provider.entryRequests(game) }.getOrDefault(emptyList()))
        }

    /** 统一入口点击分发（广播：全部插件按 id + placement 自行判断是否处理）。 */
    fun onEntryClick(id: String, placement: String, game: GameType, detail: ExtChartDetail? = null) {
        activeEntries().forEach { e ->
            runCatching { e.provider.onEntryClick(id, placement, game, detail) }
        }
    }

    fun extPageContent(id: String): (@Composable (ScrollBehavior) -> Unit)? {
        activeEntries().forEach { e ->
            val content = runCatching { e.provider.extPageContent(id) }.getOrNull()
            if (content != null) return content
        }
        return null
    }

    // ==================== 插件间通信桥 ====================

    /**
     * 插件间通信桥：向 [targetId] 插件发起动作请求并返回其响应
     * （null = 目标不存在 / 非官方插件 / 未响应该动作）。
     * 仅官方插件可被寻址：插件间交换的是敏感能力（签发凭据等），
     * 社区插件不参与。
     */
    fun extensionAction(targetId: String, action: String, arg: String): String? =
        byId(targetId)?.takeIf { it.trusted }?.let { e ->
            runCatching { e.provider.onExtensionAction(action, arg) }.getOrNull()
        }

    // ==================== 直连账户顶栏（账户页 ↔ 插件） ====================

    /**
     * 直连账户状态版本号：插件在昵称 / 登录态变化后递增，账户页顶栏 collect 触发重组。
     * （ Provider 接口是同步快照读，没有 Flow 通道，用版本号做轻量重组信号。）
     */
    val directAccountVersion: kotlinx.coroutines.flow.MutableStateFlow<Int> =
        kotlinx.coroutines.flow.MutableStateFlow(0)

    /** 插件调用：直连账户状态已变化（昵称 / 登录态 / 源切换），宿主 UI 刷新。 */
    fun notifyDirectAccountChanged() {
        directAccountVersion.value = directAccountVersion.value + 1
    }

    /** 直连源账户页顶栏状态（仅官方插件参与；无插件提供时返回 null = 不覆盖默认展示）。 */
    fun directAccountState(game: GameType): ExtDirectAccount? =
        trustedEntries().firstNotNullOfOrNull { e ->
            runCatching { e.provider.directAccountState(game) }.getOrNull()
        }

    /** 请求插件刷新直连账户状态（广播给全部官方插件，插件自行判断归属并静默失败）。 */
    fun refreshDirectAccount(game: GameType) {
        trustedEntries().forEach { e ->
            runCatching { e.provider.refreshDirectAccount(game) }
        }
    }

    /**
     * 请求退出直连账户（广播语义：由提供直连源的插件处理并回调；
     * 无插件响应时不回调——UI 只在 directAccountState != null 时展示该入口）。
     */
    fun requestDirectLogout(game: GameType, onResult: (String?) -> Unit) {
        trustedEntries().forEach { e ->
            runCatching { e.provider.requestDirectLogout(game, onResult) }
        }
    }

    /** 直连源最近一次成功更新数据的时间（无插件提供时为 0）。 */
    fun directLastUpdate(game: GameType): Long =
        trustedEntries().firstNotNullOfOrNull { e ->
            runCatching { e.provider.directLastUpdate(game) }.getOrNull()
        }?.takeIf { it > 0 } ?: 0L

    private fun byId(id: String): Entry? = entries.firstOrNull { it.id == id }
}
