package com.kira.kiba.ui.navigation

import com.kira.kiba.ui.common.LocalKibaGlassPopupHost
import com.kira.kiba.ui.common.LocalPageIsTop
import com.kira.kiba.ui.common.kibaGlassMenuAnchor
import com.kira.kiba.ui.common.rememberGlassMenuAnchor
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.drawBehind
import com.kira.kiba.core.data.ChuniRecordSync
import com.kira.kiba.core.agent.KibaAgent
import com.kira.kiba.core.listen.AgentPlaylistStore
import com.kira.kiba.core.playback.SongPlaybackController
import com.kira.kiba.core.share.ShareService
import com.kira.kiba.core.state.KibaState
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.material.SongTheme
import com.kira.kiba.core.utils.WeChatJump
import com.kira.kiba.ui.agent.AgentMemoryScreen
import com.kira.kiba.ui.agent.AgentScreen
import com.kira.kiba.ui.agent.LlmConfigScreen
import com.kira.kiba.ui.listen.DownloadsScreen
import com.kira.kiba.ui.listen.ListenScreen
import com.kira.kiba.ui.listen.AgentPlaylistDetailScreen
import com.kira.kiba.ui.listen.PlaylistDetailScreen
import com.kira.kiba.ui.me.Best50Screen
import com.kira.kiba.ui.me.Best50StateCache
import com.kira.kiba.ui.me.ChuniBestScreen
import com.kira.kiba.ui.me.FavoritesScreen
import com.kira.kiba.ui.me.LoginScreen
import com.kira.kiba.ui.majdata.MajdataChartDetailScreen
import com.kira.kiba.ui.majdata.MajdataChartPreviewScreen
import com.kira.kiba.ui.majdata.MajdataChartTopBarSlot
import com.kira.kiba.ui.majdata.MajdataLoginScreen
import com.kira.kiba.ui.majdata.MajdataScreen
import com.kira.kiba.ui.majdata.MajdataUserProfileScreen
import com.kira.kiba.ui.me.LxnsLoginScreen
import com.kira.kiba.ui.me.EasyMaiAccountScreen
import com.kira.kiba.ui.me.MeScreen
import com.kira.kiba.ui.me.MeTopBarSlot
import com.kira.kiba.ui.me.ScoreQueryScreen
import com.kira.kiba.ui.me.ScoreQueryStateCache
import com.kira.kiba.ui.me.PlateQueryScreen
import com.kira.kiba.ui.me.PlateQueryStateCache
import com.kira.kiba.ui.settings.AboutScreen
import com.kira.kiba.ui.settings.AvatarCropScreen
import com.kira.kiba.ui.settings.DeviceScoreScreen
import com.kira.kiba.ui.settings.MaterialMixScreen
import com.kira.kiba.ui.settings.SettingsScreen
import com.kira.kiba.ui.share.ShareImageAction
import com.kira.kiba.ui.songdetail.ChartDetailScreen
import com.kira.kiba.ui.songdetail.ChartPreviewPlayer
import com.kira.kiba.ui.songdetail.ChartPreviewScreen
import com.kira.kiba.ui.tools.DxConverterScreen
import com.kira.kiba.ui.tools.FriendQueryScreen
import com.kira.kiba.ui.tools.CourseQueryScreen
import com.kira.kiba.ui.tools.HotChartsScreen
import com.kira.kiba.ui.tools.MachineUpdateScreen
import com.kira.kiba.ui.tools.QrImportScreen
import com.kira.kiba.ui.tools.RatingCalcScreen
import com.kira.kiba.ui.tools.ToolboxScreen
import com.kira.kiba.ui.tools.VersionMapScreen
import com.kira.kiba.ui.songdetail.SongDetailScreen
import com.kira.kiba.ui.songplayer.NowPlayingBar
import com.kira.kiba.ui.songplayer.NOW_PLAYING_BAR_CLEARANCE
import com.kira.kiba.ui.songplayer.PlayerBarSnapshot
import com.kira.kiba.ui.songplayer.PlayerSheetOverlay
import com.kira.kiba.ui.songplayer.PlayerSheetState
import com.kira.kiba.ui.songplayer.SongPlayerScreen
import com.kira.kiba.ui.songdetail.CollectionTopBarSlot
import com.kira.kiba.ui.songdetail.SongDetailTopBarSlot
import com.kira.kiba.ui.songdetail.ChuniSongDetailTopBarSlot
import com.kira.kiba.ui.songdetail.ChuniSongDetailScreen
import com.kira.kiba.ui.songdetail.ChuniChartDetailScreen
import com.kira.kiba.ui.songs.SongGroupScreen
import com.kira.kiba.ui.material.LocalAdvancedMaterialEnabled
import com.kira.kiba.ui.material.LocalNavBarMaterial
import com.kira.kiba.ui.material.LocalTopBarActionMaterial
import com.kira.kiba.ui.material.LocalTopBarDialogMaterial
import com.kira.kiba.ui.material.MaterialFamily
import com.kira.kiba.ui.material.standardTopBarSkin
import com.kira.kiba.ui.material.liquid.LiquidNavHeight
import com.kira.kiba.ui.material.liquid.LiquidNavigationBar
import com.kira.kiba.ui.material.liquid.LiquidNowPlayingBar
import com.kira.kiba.ui.material.liquid.LocalLiquidBackdrop
import com.kira.kiba.ui.common.coverCandidateUrls
import com.kira.kiba.ui.songs.SongsScreen
import com.kira.kiba.ui.theme.KibaMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import com.kyant.backdrop.backdrops.layerBackdrop as liquidLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberLiquidLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import com.kira.kiba.ui.material.liquid.LiquidNavigationItem
import com.kira.kiba.ui.material.liquid.LiquidNowPlayingBarHeight
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassShadows
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import com.kira.kiba.R

/**
 * Kiba 主框架：Termux Ultra 同款玻璃导航体系。
 *
 * - 顶栏：原生 miuix-glass [GlassTopAppBar]（大标题 + 滚动塌缩），采样 [glassNavBackdrop]；
 * - 底栏：**Termux Ultra 默认悬浮底栏** [GlassNavigationBar]（玻璃胶囊，非液态玻璃那套）；
 * - 取景层：单一 miuix-blur layerBackdrop，顶栏与底栏共用，内容区注册到同一层。
 *
 * 二级页面（歌曲详情 / Best 50 / 成绩查询 / 模型配置 / 关于）
 * 以 [KibaSubPage] 全屏覆盖当前 Tab：顶栏切「返回 + 标题」，底栏隐藏，
 * 系统返回与顶栏返回都先退子页面（BackHandler + KibaBackAction）。
 *
 * 关键坑位规避（与 Termux Ultra 一致）：
 * - `contentWindowInsets = WindowInsets(0, 0, 0, 0)`：内容满高铺开，不被顶/底栏推开；
 * - 页面顶部留白不硬编码，取 Scaffold 内容 lambda 的 `padding.calculateTopPadding()`
 *   （顶栏塌缩时其测量高度同步收缩，常量会留下一条不透带）；
 * - 内容 Box 挂 `.layerBackdrop(glassNavBackdrop)` 供顶栏/底栏采样。
 */

/** 顶栏玻璃材质共享 MainScreen 的取景层，各页无需各自持有。 */
val LocalGlassTopAppBarBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 弹层（Dialog）玻璃材质用的取景层，与顶栏/底栏共用同一层。
 *
 * 弹层渲染在根 Scaffold 的 overlay 容器里，位于内容 Box（注册该层）**之外**，
 * 所以采样它不会成环；背后能透出的正是页面内容本身。
 */
val LocalGlassDialogBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 顶栏占位高度：页面把首个 item 压到此值之下，避免顶栏遮挡。
 * 由 MainScreen 从 Scaffold padding 现算后注入，随顶栏塌缩同步。
 */
val LocalTopBarClearance = staticCompositionLocalOf<Dp> { 0.dp }

/** 悬浮底栏占位高度（54dp 栏高 + 系统导航栏 inset），页面底部需至少留出此值。 */
val LocalNavBarBottomPadding = staticCompositionLocalOf<Dp> { 0.dp }

/** 仅系统导航栏 inset 高度：二级页面（无悬浮底栏）底部留白用。 */
val LocalSystemNavBarBottom = staticCompositionLocalOf<Dp> { 0.dp }

/**
 * 二级页面底部「正在播放」条的净占高（条高 + 与系统导航栏的间距），无播放条时为 0。
 *
 * 畅听系子页面（歌单 / Agent 歌单 / 收藏 / 下载）没有底部导航栏，播放条直接坐在底栏位置；
 * 这个值由 MainScreen 从 Scaffold 实际底栏高度现算（`bottomBarHeight - 系统导航栏`），
 * 因此「有没有播放条」两态都不需要页面自己判断，也不会和系统导航栏重复让位。
 */
val LocalNowPlayingBarInset = staticCompositionLocalOf<Dp> { 0.dp }

/**
 * 主页 Tab 底部迷你播放条的让位量（胶囊 66dp + 间距），未在播时为 0（随动画过渡）。
 *
 * 主页五个 Tab 播放期间常驻迷你条（底栏导航上方一行），页面内容自行垫高：
 * Me / Settings 走 `pageContentPadding(bottomExtra = 16 + 本值)`，Agent 聊天页把
 * 本值叠进输入栏 bottom 与消息列表 contentPadding。二级页不用（它们走
 * [LocalNowPlayingBarInset]，播放条直接坐在底栏位置、占高已由 Scaffold 现算）。
 * 值由 MainScreen 统一动画后下发，各页读现值即可，无需自带播放态侦听。
 *
 * ⚠️ 用 `compositionLocalOf`（动态）而非 `staticCompositionLocalOf`：本值随底栏
 * 收窄进度逐帧变化，动态 Local 只重组真正读取它的 composable（页面的
 * contentPadding），静态 Local 会让整个 provider 内容每帧全量重组。
 */
val LocalHomeMiniPlayerInset = compositionLocalOf { 0.dp }

/**
 * 主页底栏收窄进度（0 = 两行展开态 → 1 = 一行收窄态，随收窄弹簧逐帧变化）。
 *
 * 收窄后迷你播放条下沉进导航行、不再额外占高，页面底部「播放条让位」必须同步
 * 收缩回「正常底栏让位」，否则内容尾部会多留一条空白。各页只需把播放条那段
 * 让位乘 `(1 - 本值)`：展开态保持原让位、收窄态归零，切换与收窄动画同节拍，
 * 不会突然跳空。逐帧变化，同样是动态 Local（理由见上）。
 */
val LocalHomeBarCollapsedFraction = compositionLocalOf { 0f }

enum class KibaTab(val title: String) {
    Songs("曲库"),
    // 2.6.0：「听」更名为「畅听」（这页已经是歌单 / 推荐 / 下载 / Agent 歌单的完整听歌中枢）
    Listen("畅听"),
    Agent("Kiba"),
    // 2.6.0：「我」更名为「账户」（这页只承担账号与工具入口，曲库在曲目、听歌在畅听）
    Me("账户"),
    Settings("设置")
}

/** 二级页面（覆盖当前 Tab 的全屏子页）。 */
sealed interface KibaSubPage {
    val title: String

    /** 歌曲详情（歌曲库点击进入）。 */
    data class SongDetail(val songId: Int) : KibaSubPage {
        override val title: String = "歌曲详情"
    }

    /** 谱面详情（歌曲详情页点击难度卡进入）。 */
    data class ChartDetail(val songId: Int, val difficultyOrdinal: Int) : KibaSubPage {
        override val title: String = "谱面详情"
    }

    /** 中二节奏歌曲详情（中二节奏曲库点击进入；不支持分享）。 */
    data class ChuniSongDetail(val songId: Int) : KibaSubPage {
        override val title: String = "歌曲详情"
    }

    /** 中二节奏谱面详情（中二节奏歌曲详情页点击难度卡进入；不支持分享）。 */
    data class ChuniChartDetail(val songId: Int, val difficultyOrdinal: Int) : KibaSubPage {
        override val title: String = "谱面详情"
    }

    /** 落雪谱面预览（WebView 加载落雪官方谱面确认播放页；舞萌 + 中二共用）。
     *  URL 带 game=chunithm 即为中二预览（封面候选链按此切换）。
     *  songTitle/songSubtitle/songId/songImageUrl 透传给后台媒体通知（曲名、难度、封面）。 */
    data class ChartPreview(
        val url: String,
        val songTitle: String,
        val songSubtitle: String,
        val songId: Int,
        val songImageUrl: String,
    ) : KibaSubPage {
        override val title: String = "谱面预览"
    }

    /** 乐曲播放页（曲目列表悬浮底栏 / 曲目详情「播放乐曲」/ 媒体通知 进入）。 */
    data object SongPlayer : KibaSubPage {
        override val title: String = "正在播放"
    }

    /** Best 50（官方口径 sd 35 + dx 15）。 */
    data object Best50 : KibaSubPage {
        override val title: String = "Best 50"
    }

    /** 中二节奏 Best 50（官方口径：非当前版本 TOP30 + 当前版本 TOP20；不支持分享）。 */
    data object ChuniBest : KibaSubPage {
        override val title: String = "中二节奏 Best 50"
    }

    /** 成绩查询（EasyMai 式筛选 / 排序 / 网格，替代旧成绩记录 + 版本/等级进度）。 */
    data object ScoreQuery : KibaSubPage {
        override val title: String = "成绩查询"
    }

    /** 名牌进度（EasyMai 式牌子进度：版本总览 + 极/将/神/舞舞/霸者 + 难度明细）。 */
    data object PlateQuery : KibaSubPage {
        override val title: String = "名牌进度"
    }

    /** Majdata.Net 自制谱（浏览 / 个人主页 / 最近上传；舞萌限定入口）。 */
    data object Majdata : KibaSubPage {
        override val title: String = "Majdata 自制谱"
    }

    /** Majdata.Net 账号登录。 */
    data object MajdataLogin : KibaSubPage {
        override val title: String = "Majdata 登录"
    }

    /** Majdata.Net 自制谱面详情（试听 / 预览 / 下载）。 */
    data class MajdataChartDetail(val chartId: String) : KibaSubPage {
        override val title: String = "谱面详情"
    }

    /** Majdata.Net 自制谱面预览（站内 MajView 查看器，WebView 承载，同落雪做法）。 */
    data class MajdataChartPreview(val chartId: String) : KibaSubPage {
        override val title: String = "谱面预览"
    }

    /** Majdata.Net 用户主页（资料 + 已上传谱面；上传在系统浏览器完成）。 */
    data class MajdataUserProfile(val username: String) : KibaSubPage {
        override val title: String = "用户主页"
    }

    /** 工具箱（站外入口 + 本地小工具，2.6.0 从账户页合并成子页面）。 */
    data object Toolbox : KibaSubPage {
        override val title: String = "其它工具"
    }

    /** 单曲 Rating 计算（工具箱）。 */
    data object RatingCalc : KibaSubPage {
        override val title: String = "单曲 Rating 计算"
    }

    /** 版本名称对照表（工具箱）。 */
    data object VersionMap : KibaSubPage {
        override val title: String = "版本对照表"
    }

    /** 热门乐曲排行（工具箱，水鱼谱面统计）。 */
    data object HotCharts : KibaSubPage {
        override val title: String = "热门乐曲排行"
    }

    /** 查朋友（落雪开发者 API，按好友码查他人公开数据）。 */
    data object FriendQuery : KibaSubPage {
        override val title: String = "查朋友"
    }

    /** 段位查询（落雪 courses：段位/真段位/随机，含曲目与血量规则）。 */
    data object CourseQuery : KibaSubPage {
        override val title: String = "段位查询"
    }

    /** Agent 模型配置（LLM）。 */
    data object LlmConfig : KibaSubPage {
        override val title: String = "模型配置"
    }

    /** Agent 长期记忆（跨会话记住的偏好与要求，可手动编辑）。 */
    data object AgentMemory : KibaSubPage {
        override val title: String = "长期记忆"
    }

    /** 查分器登录（水鱼；账号密码 + OAuth 设备码。独立子页避免弹层与软键盘冲突）。 */
    data object Login : KibaSubPage {
        override val title: String = "水鱼账户登录"
    }

    /** 落雪账户登录（OAuth 授权 + 个人 API 密钥双通道，舞萌 / 中二通用）。 */
    data object LxnsLogin : KibaSubPage {
        override val title: String = "落雪账户登录"
    }

    /** 曲目归类分组子页面（按版本 / 等级 / MASTER 谱师 / 曲师）。 */
    data class SongGroup(
        val mode: com.kira.kiba.core.model.SongGroupMode,
        val key: String,
    ) : KibaSubPage {
        // 等级分组的 key 是裸等级字符串（如 "13+"），加前缀让标题一眼可辨
        override val title: String =
            if (mode == com.kira.kiba.core.model.SongGroupMode.LEVEL) "等级 $key" else key
    }

    /** 机台成绩更新（VPN 抓包方案）。 */
    data object MachineUpdate : KibaSubPage {
        override val title: String = "机台成绩更新"
    }

    /** 二维码导入成绩（免 VPN：官方二维码 + 水鱼导入令牌）。 */
    data object QrImport : KibaSubPage {
        override val title: String = "二维码导入成绩"
    }

    /** 接入第三方解析服务账号（登录/注册 + 同步管理）。 */
    data object GatewayAccount : KibaSubPage {
        override val title: String = "接入 Easymai 账号"
    }

    /** DX 分数转换（判定数量 → 达成率 / Rating）。 */
    data object DxConverter : KibaSubPage {
        override val title: String = "DX 分数转换"
    }

    /** 我的收藏（收藏的歌曲列表）。 */
    data object Favorites : KibaSubPage {
        override val title: String = "我的收藏"
    }

    /** 歌单详情（「听」页我的歌单点入）。 */
    data class ListenPlaylist(val playlistId: Long) : KibaSubPage {
        override val title: String = "歌单"
    }

    /** Agent 歌单详情（「畅听」页历史歌单入口；曲目不可增删，可整单播放 / 删除）。 */
    data class ListenAgentPlaylist(val id: String) : KibaSubPage {
        override val title: String = "Agent 歌单"
    }

    /** 我的下载（「听」页入口；已下载乐曲的试听与删除）。 */
    data object ListenDownloads : KibaSubPage {
        override val title: String = "我的下载"
    }

    /** 设备性能评分（设置页点击评分行进入；2.6.0 从摘要行独立成页）。 */
    data object DeviceScore : KibaSubPage {
        override val title: String = "设备性能评分"
    }

    /** 混搭材质配置（设置 → 材质风格「混搭」→「配置混搭材质」）。 */
    data object MaterialMix : KibaSubPage {
        override val title: String = "配置混搭材质"
    }

    /** 插件管理（设置 → 插件 → 进入本页）：安装 / 卸载 / 启停 + 申请的入口位置展示。 */
    data object Plugins : KibaSubPage {
        override val title: String = "插件"
    }

    /** 自定义头像（设置页点击进入）：选图 → 1:1 裁切 → 落盘，账户页顶栏立刻生效。 */
    data object AvatarCrop : KibaSubPage {
        override val title: String = "自定义头像"
    }

    /** 关于。 */
    data object About : KibaSubPage {
        override val title: String = "关于"
    }

    /** 本地扩展宿主页面（扩展模块经宿主导航打开；无扩展注册时内容为空占位）。 */
    data class ExtPage(val id: String, override val title: String) : KibaSubPage
}

/**
 * 畅听系的「集合类」子页面：没有底部导航栏，但「正在播放」条要落到底栏位置。
 *
 * 只认这四页。歌曲详情 / 谱面详情自带「播放乐曲」按钮，播放器页本身就是全屏播放，
 * 底下再挂一条播放条只会和页面内容抢位置；谱面预览是 WebView，也不适合压一条底栏。
 */
private fun KibaSubPage.showsNowPlayingBar(): Boolean = when (this) {
    is KibaSubPage.ListenPlaylist,
    is KibaSubPage.ListenAgentPlaylist,
    is KibaSubPage.ListenDownloads,
    is KibaSubPage.Favorites -> true

    else -> false
}

/**
 * 底栏用的播放状态快照。
 *
 * 只投影 NowPlayingBar 需要的字段。播放中 positionMs 每 500ms 刷新完整 PlayerState，
 * 直接 collect 会把玻璃底栏拖进同频重组（glass 修饰符的 effects lambda 每次重组都是
 * 新实例 → invalidateDrawCache → 全套取景重录 + 重模糊），滚动时表现为底栏细微抖动。
 * derivedStateOf 按结构相等过滤，位置刷新不再触发重组。
 */
@Composable
private fun rememberPlayerBarSnapshot(): PlayerBarSnapshot {
    val source = SongPlaybackController.state.collectAsState()
    return remember(source) { derivedStateOf { PlayerBarSnapshot.of(source.value) } }.value
}

private fun tabIcon(tab: KibaTab) = when (tab) {
    KibaTab.Songs -> MiuixIcons.Music
    KibaTab.Listen -> MiuixIcons.Album
    KibaTab.Agent -> MiuixIcons.AiScan
    KibaTab.Me -> MiuixIcons.Contacts
    KibaTab.Settings -> MiuixIcons.Settings
}

/**
 * 底栏五个 tab 的**多彩选中态**（每 tab 一色，亮 / 暗主题各一档；未选中保持中性色）。
 *
 * 色系分配：曲目=蓝、畅听=绿、Kiba=紫、账户=橙、设置=青——
 * 与卡片图标彩色化（[com.kira.kiba.ui.common.KibaIconTint]）同一套语义：
 * 蓝账户系 / 绿数据系 / 紫 AI 系 / 橙工具系 / 青信息系。
 */
private fun tabAccentColor(tab: KibaTab, dark: Boolean): Color = when (tab) {
    KibaTab.Songs -> if (dark) Color(0xFF6AA9FF) else Color(0xFF2E7CF6)
    KibaTab.Listen -> if (dark) Color(0xFF5FDD8D) else Color(0xFF2FAE5B)
    KibaTab.Agent -> if (dark) Color(0xFFC688FB) else Color(0xFF9F51DC)
    KibaTab.Me -> if (dark) Color(0xFFFFB74D) else Color(0xFFF29200)
    KibaTab.Settings -> if (dark) Color(0xFF54CFE0) else Color(0xFF0E9AA7)
}

/** Termux Ultra 浮动玻璃底栏的固定栏高（GlassNavigationBarDefaults.Height）。 */
private val GLASS_NAV_HEIGHT = 54.dp

/**
 * 主页 Tab 横向切换的缓动：快起慢收的三次贝塞尔（非线性）。
 * 比 material 标准 easing 更"利落"——推屏一开始就走，尾段慢慢咬合。
 */
private val TabSwitchEasing = CubicBezierEasing(0.22f, 0.85f, 0.16f, 1f)

/** 卡片展开 / 播放页上拉的缓动：强调减速曲线（快起步、缓落点），非线性。 */
private val ExpandDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** 卡片收缩 / 播放页下沉的缓动：强调加速曲线（快起步、干脆离场），非线性。 */
private val ExpandAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * 曲目详情页的「卡片展开式」转场容器（高级动画，评分 > 40 分才启用）。
 *
 * - push（navForward=true）：详情页从触发它的曲目卡片矩形非线性展开到全屏；
 * - pop 回列表：详情页从全屏非线性收缩回卡片矩形；
 * - 子页↔子页（详情内再进谱面详情 / 预览 / 播放页）：进度恒 1，不重复动画；
 *   pop 从其他子页回到详情：进度恒 1，也不重复动画；
 * - TopBar 动画由转场 spec 侧置为瞬时切换，避免与本几何动画叠加。
 *
 * 实现要点：进度用实例级 [Animatable] 自管，而不是挂在 AnimatedContent 的转场上
 * （内容 lambda 里的 `transition` 是子转场 Transition<EnterExitState>，语义不对，
 * 且父转场结束就会卸载退场内容、把自管动画掐死）。为了让收缩动画能播完，
 * cardShrinkOut 分支的退场 spec 用「零位移占位 slideOut」把转场时钟撑到 400ms；
 * 详情退场收缩期间由调用方传入的 isActive/shrinkOnExit 判定并 zIndex 压顶。
 *
 * @param sourceRect    触发进入的卡片窗口矩形（展开/收缩的目标位置）
 * @param enteredByPush 首次组合时的 push 方向快照（只在 remember 初始化里读一次）
 * @param isActive      本页当前是否处于返回栈顶
 * @param shrinkOnExit  退场目的地是否是列表（subStack 已空 → 回到 Tab）
 */
@Composable
private fun SongDetailExpandHost(
    sourceRect: Rect?,
    enteredByPush: Boolean,
    isActive: Boolean,
    shrinkOnExit: Boolean,
    content: @Composable () -> Unit,
) {
    if (sourceRect == null || !KibaMotion.advancedAnimationsEnabled) {
        content()
        return
    }
    // push 进入 → 从 0 起步展开；pop 回到本页（返回恢复）→ 直接满屏，不重播动画
    val progress = remember { Animatable(if (enteredByPush) 0f else 1f) }
    // 收缩退场（回列表）时压在目标页之上，否则收缩中的详情页会被下层页面盖住
    val onTop = !isActive && shrinkOnExit
    LaunchedEffect(isActive, shrinkOnExit) {
        when {
            // 成为栈顶：展开到位。push 时从 0 走到 1；pop 回到本页时已在 1，空转
            isActive -> progress.animateTo(
                1f,
                tween(KibaMotion.millis(420), easing = ExpandDecelerateEasing),
            )
            // 退回列表：从 1 收缩到 0（卡片矩形）
            shrinkOnExit -> progress.animateTo(
                0f,
                tween(KibaMotion.millis(360), easing = ExpandAccelerateEasing),
            )
            // 进了别的子页：保持满屏（进度不动），等下次要么恢复要么淡出
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (onTop) 1f else 0f),
    ) {
        // 容器矩形存 state、在 graphicsLayer（绘制期）里读：顶栏塌缩每帧改变容器
        // 位置时只触发下一帧重算几何，不触发重组
        val containerRect = remember { mutableStateOf<Rect?>(null) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { containerRect.value = it.boundsInWindow() }
                .graphicsLayer {
                    val cb = containerRect.value
                    val p = progress.value
                    if (cb == null || cb.width <= 0f || cb.height <= 0f || p >= 1f) {
                        // 无几何或动画已完成：原样满屏渲染
                        alpha = 1f
                        return@graphicsLayer
                    }
                    alpha = if (onTop) {
                        // 收缩末段快速淡出，避免缩到卡片矩形瞬间消失的突兀感
                        (p / 0.12f).coerceIn(0f, 1f)
                    } else {
                        // 展开初期快速淡入，避免缩放中的页面文字刺眼
                        (p * 2.5f).coerceIn(0f, 1f)
                    }
                    val sx = (sourceRect.width / cb.width).coerceAtLeast(0.01f)
                    val sy = (sourceRect.height / cb.height).coerceAtLeast(0.01f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = lerp(sx, 1f, p)
                    scaleY = lerp(sy, 1f, p)
                    translationX = lerp(sourceRect.left - cb.left, 0f, p)
                    translationY = lerp(sourceRect.top - cb.top, 0f, p)
                    clip = true
                    shape = RoundedCornerShape(lerp(20.dp, 0.dp, p))
                },
        ) {
            content()
        }
    }
}

@Composable
fun KibaMainScreen() {
    val context = LocalContext.current
    val tabs = KibaTab.values()
    var selectedTab by remember { mutableStateOf(KibaTab.Songs) }
    // 当前游戏（舞萌 / 中二节奏）：唯一的可观察副本，SpUtil 仍是持久化落点。
    // 开关渲染在顶栏大标题行（2.4.0），曲目页通过参数读写，不再自带一份局部状态。
    var gameType by remember { mutableStateOf(SpUtil.getGameType()) }
    fun selectGameType(type: GameType) {
        if (type == gameType) return
        gameType = type
        SpUtil.setGameType(type)
    }

    // 二级页面栈：非空时覆盖当前 Tab（顶栏带返回、底栏隐藏），支持多层逐级返回
    var subStack by remember { mutableStateOf<List<KibaSubPage>>(emptyList()) }
    // 导航方向：true=前进入栈，false=后退出栈（驱动页面切换动画方向）
    var navForward by remember { mutableStateOf(true) }
    // ── 预测性返回手势（predictive back）──
    // 系统把返回手势的进度事件流推给 PredictiveBackHandler：手势进行中当前二级页随
    // 进度缩小 / 贴边 / 出圆角（见外层 Scaffold 的 graphicsLayer），松手提交才真正出栈，
    // 取消则弹回原位——普通 BackHandler 没有进度流，表现为提交前零反馈、松手瞬切。
    val predictiveBackProgress = remember { Animatable(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    // ── 连贯返回动画（预测性返回 + 确认返回组合动画）──
    // 提交（松手）后页面从手势停住的进度继续「飞出」，而不是归零 + 重启
    // AnimatedContent 转场：flyOutProgress 是飞出段的接力进度，飞出完成后与
    // 预览层做无感交接（卸预览 → 下一帧 popPage），交接那一帧用 snap 转场。
    val flyOutProgress = remember { Animatable(0f) }
    var flyOutJob by remember { mutableStateOf<Job?>(null) }
    var suppressPageTransition by remember { mutableStateOf(false) }
    // 本次 push 携带的曲目卡片矩形（卡片 onClick 时 offer、pushPage 里 take）：
    // 非空且评分达标时详情页做卡片展开式转场；其他入口 push 取到 null，同时清掉陈旧值
    var expandSourceRect by remember { mutableStateOf<Rect?>(null) }
    // 出发时刻顶栏是否已收窄（resetTopBar 前抓快照）：收窄态出发的顶栏转场跳过下沉动画
    var topBarWasCollapsed by remember { mutableStateOf(false) }

    // 顶栏塌缩行为：rememberSaveable 状态，切 tab / 进程恢复都不丢
    val topAppBarState = rememberTopAppBarState()
    val scrollBehavior: ScrollBehavior = MiuixScrollBehavior(topAppBarState)

    // 大标题行里的「舞萌 / 中二」开关是否还该接收点击。
    //
    // 折叠后大标题只是被 miuix 画成透明，那颗开关仍挂在原位；它的两个 44dp 段各有一颗
    // clickable，Compose 命中带 pointerInput 的节点后就不再往下探，于是这块**看不见**的
    // 区域会把顶栏右侧按钮的点击整块吃掉（折叠态按钮全点不动，展开就正常）。
    // 折叠过半就置 false → [KibaGameSwitch] 内部干脆不组合 clickable，事件穿透给按钮。
    //
    // 阈值取折叠量的一半而不是「contentOffset < 0」：轻微回弹时大标题还基本可见，
    // 此时点开关应该照常生效。heightOffsetLimit 不是 snapshot state，但 derivedStateOf
    // 每次随 contentOffset 重算时都会读到它的当前值，不会卡住。
    val gameSwitchInteractive by remember(topAppBarState) {
        derivedStateOf {
            val limit = topAppBarState.heightOffsetLimit
            limit >= 0f || topAppBarState.contentOffset > limit * 0.5f
        }
    }

    // 材质区域（混搭 MIX 口径）：区域 CompositionLocal 已在 MainActivity 提供时做过
    // 「真·高级材质开启」闸门（关闭时全 SOFT = 未开启的原生控件路径），此处直接比较。
    // - topBarLiquid：顶栏本体（含转场收窄口径），跟「标题栏和对话框」区域材质；
    // - navLiquid：底部导航栏 / 迷你条状态卡 / 导航栏收窄态控件，跟「导航栏」
    //   区域材质——迷你条与导航栏同栈，统一材质避免半边底栏拼缝；
    // - anyLiquid：任一区域为液态即挂载 kyant 液态取景链（液态控件采样需要）。
    val topBarLiquid = LocalTopBarDialogMaterial.current == MaterialFamily.LIQUID
    val topBarActionLiquid = LocalTopBarActionMaterial.current == MaterialFamily.LIQUID
    val navLiquid = LocalNavBarMaterial.current == MaterialFamily.LIQUID
    val advancedMaterial = LocalAdvancedMaterialEnabled.current
    // 任一区域为液态都要挂 kyant 取景链：混搭时若只有「标题栏按钮」为液态，
    // 液态按钮内部同样要采样 LocalLiquidBackdrop，漏挂会退化成兜底材质。
    val anyLiquid = topBarLiquid || topBarActionLiquid || navLiquid

    // ── 页面状态保留（返回不回顶）──
    // - 页面内容包 SaveableStateProvider：push 子页时列表 state 存入 holder，
    //   返回时原样恢复（滚动位置不丢）；
    // - 顶栏塌缩状态按页面记忆：push 时存旧页，返回时恢复旧页（不强制展开）；
    // - 强制「回顶 + 展开顶栏」只保留在两处：切主页 Tab、push 进新子页。
    val pageStateHolder = rememberSaveableStateHolder()
    // ⚠️ 预览层（预测性返回下层镜像）与正式页**共用真实 holder**：预览看到的
    // 滚动位置 / rememberSaveable 状态与提交后正式页恢复的完全同源，飞出交接
    // 逐像素无缝。代价是 SaveableStateProvider 组合即消费整包 saved state——
    // **popPage 必须在预览层卸载（onForgotten 回存）后的下一帧执行**，时序见
    // 返回 handler 的交接代码；取消路径预览层随弹回收走，同样安全。
    val topBarMemory = remember { mutableMapOf<Any, Pair<Float, Float>>() }
    val frameScope = rememberCoroutineScope()


    // SaveableStateProvider 的 key 必须是 Bundle 可存类型（data class 会直接抛
    // IllegalArgumentException 崩溃），所以统一用稳定字符串作页面 key，
    // topBarMemory 也用同一个 key，保证存取一致。
    fun pageKey(page: Any): String = when (page) {
        is KibaTab -> "tab:${page.name}"
        is KibaSubPage.SongDetail -> "sub:song:${page.songId}"
        is KibaSubPage.ChartDetail -> "sub:chart:${page.songId}:${page.difficultyOrdinal}"
        is KibaSubPage.ChuniSongDetail -> "sub:chuni:song:${page.songId}"
        is KibaSubPage.ChuniChartDetail -> "sub:chuni:chart:${page.songId}:${page.difficultyOrdinal}"
        is KibaSubPage.SongGroup -> "sub:group:${page.mode.key}:${page.key}"
        is KibaSubPage -> "sub:${page.javaClass.simpleName}"
        else -> page.toString()
    }

    fun saveTopBar(page: Any) {
        topBarMemory[pageKey(page)] = topAppBarState.heightOffset to topAppBarState.contentOffset
    }

    /**
     * 出发时刻顶栏是否已「收窄 / 封面隐藏」，用于决定顶栏转场是否退化为瞬切。
     *
     * - 柔光玻璃+：沿用 [topAppBarState.heightOffset] 口径（顶栏真的靠收缩）。
     * - 液态玻璃：顶栏高度恒定、不靠收缩，但谱面详情 / 播放页在折叠态用
     *   [topAppBarState.contentOffset] < 0 隐藏封面。若只是把液态下所有退场都判成「收窄」，
     *   会丢掉其它二级页的下沉动画（既有口径刻意避免）。因此仅对「带封面的三类二级页」
     *   用 contentOffset 判定：返回该页时共享 state 被立即重置会闪一下封面，瞬切可掩盖，
     *   与柔光玻璃+ 表现一致；其余液态子页仍保留下沉动画。
     */
    fun topBarCollapseSnapshot(): Boolean {
        val out = subStack.lastOrNull()
        val sinkWithCover = out is KibaSubPage.SongDetail ||
            out is KibaSubPage.ChuniSongDetail ||
            out is KibaSubPage.SongPlayer
        return if (topBarLiquid) {
            sinkWithCover && topAppBarState.contentOffset < 0f
        } else {
            topAppBarState.heightOffset < -1f
        }
    }

    fun restoreTopBar(page: Any) {
        val (h, c) = topBarMemory[pageKey(page)] ?: (0f to 0f)
        topAppBarState.heightOffset = h
        topAppBarState.contentOffset = c
        // 返回后的头几帧，新页顶栏尚未重新测量出自己的 heightOffsetLimit：
        // 恢复值会被上一页残留的（通常更小的）limit clamp 掉——大封面页的
        // 折叠量（如 -1200）被普通页残留 limit（如 -176）压平，待新页 limit
        // 测量完成后 heightOffset 还停在残值，collapsedFraction 掉到接近 0
        // → **大标题闪现一帧**再被旧的两帧重写拉回（用户实测可见闪现）。
        // 修复：逐帧重写恢复值（帧回调先于下一帧渲染执行），limit 就位后的
        // 第一帧即恢复正确的折叠量，不再有中间错态帧。
        frameScope.launch {
            repeat(8) {
                withFrameNanos { }
                topAppBarState.heightOffset = h
                topAppBarState.contentOffset = c
            }
        }
    }

    // 每进入新页面（入栈/切 Tab）都把共享的顶栏状态归零：旧页面列表 state 已存入
    // holder（返回时恢复），新页面顶栏必须回到展开态，否则折叠状态会泄漏到新页面。
    fun resetTopBar() {
        topAppBarState.contentOffset = 0f
        topAppBarState.heightOffset = 0f
    }

    val density = LocalDensity.current
    // 隐藏手势提示线后 navigationBars inset 可能为 0，保底 12dp 贴屏幕底边
    val systemNavBarsHeight = with(density) {
        maxOf(WindowInsets.navigationBars.getBottom(density), 12.dp.roundToPx()).toDp()
    }

    // ── 「正在播放」条跟手上拉展开的播放页 sheet（Apple Music 式）──
    // 上拖迷你条 = 逐帧跟手展开全屏播放页（覆盖层，不走路由压栈，主线的
    // 「点按进播放页 = 路由返回上个页面」语义原样保留）；松手按「位置过半 /
    // 速度足够」双阈值落点，甩动动能带进弹簧。点按路径不变。
    val playerSheet = remember { PlayerSheetState(frameScope) }
    // ── 底栏滚动收窄（AM++ iOS 底栏动画）状态机 ──
    // 上滑累计 ≥64dp 收窄成一行（左：当前页 tag 胶囊 / 中：迷你条 / 右：账户控件），
    // 下滑或点左胶囊展开；点账户控件展开并跳账户页。几何/弹簧口径见 KibaBarCollapse.kt。
    // 声明位置必须先于 pushPage/popPage（局部函数前向引用局部 val 不被 Kotlin 允许）。
    val barCollapse = remember { BarCollapseState(frameScope) }
    // 收窄触发：累计滚动距离（AM++ 口径 64dp 阈值）。方向反转清零；触发后清零
    // 重新累计 —— 连续上滑只触发一次，回滑要再累计 64dp 才展开。
    val barCollapseScroll = remember(barCollapse) {
        object : NestedScrollConnection {
            private var acc = 0f
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // 二级页没有导航栏可收；播放页 sheet 激活时不叠加收窄变换
                if (subStack.isNotEmpty() || playerSheet.effectiveProgress > 0f) {
                    acc = 0f
                    return Offset.Zero
                }
                val dy = consumed.y + available.y
                if (dy != 0f) {
                    if (acc * dy < 0f) acc = 0f
                    acc += dy
                    val threshold = with(density) { 64.dp.toPx() }
                    when {
                        // 上滑看更多内容（dy<0）→ 收窄成一行；下滑回看（dy>0）→ 展开
                        acc <= -threshold -> {
                            acc = 0f
                            barCollapse.request(true)
                        }
                        acc >= threshold -> {
                            acc = 0f
                            barCollapse.request(false)
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }

    fun pushPage(page: KibaSubPage) {
        navForward = true
        // 压栈离开主页面：底栏收窄态复位（AM++ 同款：换页回两行）
        barCollapse.expand()
        // 卡片点击路径会在 push 前上报卡片矩形：这里一次性取走（其他入口取到 null，
        // 同时把上一次展开残留的矩形清掉，不会误用到本次）
        expandSourceRect = PageTransitionSource.take()
        // 在 reset 前抓出发页顶栏是否已收窄：收窄态出发的转场不做下沉动画
        // （收窄态高度与展开态差异大，强行下沉会出现大标题残影跳变，用户实测反馈）
        // 液态玻璃顶栏高度恒定、不靠收缩，不存在「大标题残影」问题，
        // 也不能用 heightOffset 判定（它只是折叠进度的驱动量）——否则液态模式下
        // 进出二级页会被误判成「从收窄态出发」而退化成纯淡切，丢掉下沉动画。
        topBarWasCollapsed = topBarCollapseSnapshot()
        saveTopBar(subStack.lastOrNull() ?: selectedTab)
        // 进新子页 = 新导航：清掉该页残留的旧状态（比如之前访问过同一首歌）
        // 注意 holder/topBarMemory 实际都以 pageKey() 字符串为 key，必须传转换后的 key，
        // 否则 enum/data class 匹配不上，旧滚动位置清不掉（表现为顶栏展开但页面没回顶）。
        pageStateHolder.removeState(pageKey(page))
        topBarMemory.remove(pageKey(page))
        // 进程级快照缓存里的滚动位置同属「上一次浏览」的残留：带详情快照重进页面
        // 应该从顶部开始，而不是从上次滚到的中间进入（Best50 / 成绩查询 / 名牌查询）。
        // 只清滚动位置，数据快照保留——首帧渲染上次数据仍能避免列表空测量钳位。
        when (page) {
            is KibaSubPage.Best50 -> {
                Best50StateCache.scrollIndex = 0
                Best50StateCache.scrollOffset = 0
            }
            is KibaSubPage.ScoreQuery -> {
                ScoreQueryStateCache.scrollIndex = 0
                ScoreQueryStateCache.scrollOffset = 0
            }
            is KibaSubPage.PlateQuery -> {
                PlateQueryStateCache.scrollIndex = 0
                PlateQueryStateCache.scrollOffset = 0
            }
            else -> {}
        }
        subStack = subStack + page
        resetTopBar()
    }

    fun popPage() {
        if (subStack.isNotEmpty()) {
            navForward = false
            barCollapse.expand()
            // 液态玻璃顶栏高度恒定、不靠收缩，不存在「大标题残影」问题，
        // 也不能用 heightOffset 判定（它只是折叠进度的驱动量）——否则液态模式下
        // 进出二级页会被误判成「从收窄态出发」而退化成纯淡切，丢掉下沉动画。
        topBarWasCollapsed = topBarCollapseSnapshot()
            val back = subStack.dropLast(1).lastOrNull() ?: selectedTab
            subStack = subStack.dropLast(1)
            // 返回上一页：恢复其滚动位置与顶栏塌缩状态，不强制回顶/展开
            restoreTopBar(back)
        }
    }

    // 点媒体通知「回到预览页」：通知 contentIntent → MainActivity 转发
    // （onCreate/onNewIntent）→ ChartPreviewPlayer.requestReopen()，这里消费后
    // pushPage 回 ChartPreview——复用保留的 WebView，播放进度不丢。
    // 已在本页（同 url）时忽略，避免栈里叠出重复的预览页。
    fun reopenChartPreview() {
        val url = ChartPreviewPlayer.currentUrl ?: return
        val top = subStack.lastOrNull()
        if (top is KibaSubPage.ChartPreview && top.url == url) return
        pushPage(
            KibaSubPage.ChartPreview(
                url = url,
                songTitle = ChartPreviewPlayer.title,
                songSubtitle = ChartPreviewPlayer.subtitle,
                songId = ChartPreviewPlayer.songId,
                songImageUrl = ChartPreviewPlayer.songImageUrl,
            ),
        )
    }

    // 点媒体通知「回到播放页」：与谱面 reopen 同款双通道。已在播放页时忽略。
    fun reopenSongPlayer() {
        val top = subStack.lastOrNull()
        if (top is KibaSubPage.SongPlayer) return
        pushPage(KibaSubPage.SongPlayer)
    }

    // ── 本地扩展宿主装配：扩展页导航 + 宿主级对话框（无扩展注册时两者从不被触发）──
    var extHostDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    // 通知权限请求器：插件长任务（批量执行等）启动前经宿主发起 Android 13+
    // POST_NOTIFICATIONS 运行时权限请求。回调在非主线程转发回 launcher。
    val extNotifPermitLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        com.kira.kiba.core.host.AppExtensions.pendingNotificationPermitResult?.invoke(granted)
        com.kira.kiba.core.host.AppExtensions.pendingNotificationPermitResult = null
    }
    DisposableEffect(Unit) {
        com.kira.kiba.core.host.AppExtensions.pageOpener = { id, title ->
            pushPage(KibaSubPage.ExtPage(id, title))
        }
        // 插件请求打开 Kiba 原生歌曲详情（按曲库 id，与曲库点击同一路由）
        com.kira.kiba.core.host.AppExtensions.songDetailOpener = { songId ->
            pushPage(KibaSubPage.SongDetail(songId))
        }
        com.kira.kiba.core.host.AppExtensions.hostDialog = { title, message ->
            android.util.Log.d("KibaExt", "hostDialog: $title / $message")
            extHostDialog = title to message
        }
        com.kira.kiba.core.host.AppExtensions.notificationPermissionRequester = { onResult ->
            com.kira.kiba.core.host.AppExtensions.pendingNotificationPermitResult = onResult
            extNotifPermitLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        onDispose {
            com.kira.kiba.core.host.AppExtensions.pageOpener = null
            com.kira.kiba.core.host.AppExtensions.songDetailOpener = null
            com.kira.kiba.core.host.AppExtensions.hostDialog = null
            com.kira.kiba.core.host.AppExtensions.notificationPermissionRequester = null
            com.kira.kiba.core.host.AppExtensions.pendingNotificationPermitResult = null
        }
    }
    LaunchedEffect(Unit) {
        if (ChartPreviewPlayer.consumePendingReopen()) reopenChartPreview()
        ChartPreviewPlayer.reopenFlow.collect { reopenChartPreview() }
    }

    LaunchedEffect(Unit) {
        if (SongPlaybackController.consumePendingReopen()) reopenSongPlayer()
        SongPlaybackController.reopenFlow.collect { reopenSongPlayer() }
    }

    // ── 状态栏图标外观兜底 ──
    // 封面顶栏页（歌曲详情 / 播放页 / 中二 / 收藏 / 账户）各自按封面亮度写
    // isAppearanceLightStatusBars；离开封面页后无人再写。此前靠旧页顶栏的
    // onDispose 恢复主题默认，但它分不清「真正退出」与「被 push 覆盖」——
    // 转场结束旧页卸载时会把新页已按封面设置的值一并覆盖（表现：从曲目详情页
    // 点试听进播放页，状态栏停在旧页的主题默认色，播放列表面板收窄再展开才恢复）。
    // 现在恢复职责收敛到这里：每次页面栈 / Tab 变化先恢复主题默认；若新栈顶是
    // 封面页，其顶栏槽组合更深、effect 启动更晚，随后覆盖为封面值——进入播放页
    // 状态栏从首帧起就按封面亮度决定深浅。普通页 / Tab 则保持默认。
    val statusActivity = remember(context) {
        var c: android.content.Context? = context
        while (c is ContextWrapper) {
            if (c is android.app.Activity) break
            c = c.baseContext
        }
        c as? android.app.Activity
    }
    // 明暗判定必须与 KibaTheme 的 colorSchemeMode 同源。此前读
    // `colorScheme.background.luminance()`：该 token 在浅色主题下也可能是深色底，
    // 会误判为暗 → 状态栏恒白字、切换亮暗主题也不变（混搭自定义标题栏后暴露）。
    // 改回主题模式源头：Light 恒亮 / Dark 恒暗 / System 跟随系统，与 KibaTheme
    // 的 ColorSchemeMode.Light/Dark/System 完全一致（dynamicColor 只换配色不改明暗）。
    val themeMode by KibaState.themeMode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val themeIsDark = when (themeMode) {
        KibaState.ThemeMode.Light -> false
        KibaState.ThemeMode.Dark -> true
        KibaState.ThemeMode.System -> systemDark
    }
    // 上拉播放页 sheet 走的是独立 PlayerSheetState（不走 subStack）：展开时其内部
    // SongDetailTopBarSlot 按封面写状态栏白字，收起（collapse）不改 subStack/selectedTab，
    // 若兜底 key 不含 sheet 状态就不会重启 → 白字残留（实证：拉出播放页再返回仍白）。
    // 把 composed 作为 snapshot state 纳入 key：sheet 收起动画结束卸载时兜底重启、写回
    // 主题默认色；展开时兜底先写默认、sheet 顶栏组合更深随后按封面覆盖，时序不变。
    val playerSheetComposed by remember { derivedStateOf { playerSheet.composed } }
    // 曲目页搜索展开态（提升到本层：搜索覆盖层展开时顶栏与底栏一起让位，
    // 关闭后恢复；SongsScreen 通过 onSearchActiveChange 回写本状态）
    var songsSearchActive by remember { mutableStateOf(false) }
    // 4.3.8 曲库国服主题：曲库主列表页且主题开关开启时，状态栏图标保持白色
    // （顶栏已染成品红主题色，深色图标不可读）；切到子页/其他 tab 立即恢复主题默认。
    // 激活口径与顶栏/底栏着色完全一致：Songs tab + 无子页 + LocalEnabled。
    // 搜索页例外：覆盖层不带品红顶栏，状态栏图标须回到按亮/暗主题自动变化，
    // 否则亮色主题下白图标落在浅色搜索页上不可见。
    val songThemeEnabledHere = SongTheme.LocalEnabled.current
    val songThemeStatusBar by remember(songThemeEnabledHere) {
        derivedStateOf {
            songThemeEnabledHere && selectedTab == KibaTab.Songs && subStack.isEmpty() &&
                !songsSearchActive
        }
    }
    LaunchedEffect(
        statusActivity, themeIsDark, subStack, selectedTab, playerSheetComposed, songThemeStatusBar,
    ) {
        val window = statusActivity?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars =
            if (songThemeStatusBar) false else !themeIsDark
    }
    // 曲目页顶栏 Sort 按钮 → 排序 / 归类选择弹层（曲目页不再放独立归类卡）
    var songsShowGroupPicker by remember { mutableStateOf(false) }
    // 曲目归类分组子页顶栏「显示方式」按钮 → 列表 / 网格菜单（同 songsShowGroupPicker 接线）
    var songGroupShowDisplayPicker by remember { mutableStateOf(false) }
    // Kiba 页顶栏「功能」按钮 → 技能级联弹层（与曲目页 Sort 按钮同一套接线：
    // 顶栏只负责触发，弹层本体留在 AgentScreen 的 Scaffold content 内取 MiuixPopupHost）
    var agentShowFunctionPopup by remember { mutableStateOf(false) }
    // 玻璃菜单锚点（4.0.4）：高级材质下顶栏按钮菜单走 GlassTransformPopup，
    // 锚点挂在对应按钮上上报矩形；关闭时为 null，菜单走 miuix Overlay 系回落。
    val agentFunctionAnchor = rememberGlassMenuAnchor()
    val songGroupDisplayAnchor = rememberGlassMenuAnchor()
    // 系统返回：先退二级页面（出栈），清空后再放行给 Activity。
    // PredictiveBackHandler 替代普通 BackHandler 适配预测性返回手势：
    // - 手势进行中：progress 持续写入 predictiveBackProgress，页面随之缩小贴边；
    //   同时 predictiveBackTarget 记录「将要回到的页面」（栈下层或当前 Tab），
    //   内容区在缩小层之下渲染它的真实内容（下层预览）——与系统预测性返回一致，
    //   而非露出纯色底。提交/取消后清掉。
    // - 手势提交：事件流正常结束 → 清预览、popPage()（走 AnimatedContent 的返回转场）；
    // - 手势取消：collect 被 cancel → spring 弹回 0，页面恢复原样；预览层保留到
    //   弹回动画结束再收走（弹回过程中下层内容可见，观感连续）；
    // - API 33 等不支持进度回调的设备：事件流无进度直接完成，行为退化为普通返回出栈。
    // 顶栏实测遮挡量（Scaffold padding 现算后写入）：renderPage（页面统一渲染入口）
    // 需要它给插件页 provide 布局契约——renderPage 定义在 Scaffold content 之外，
    // 拿不到 content lambda 的局部 padding，所以用这个函数级状态中转。
    // Scaffold content 每次重组写入最新值（值不变不触发额外重组）。
    var topBarClearanceDp by remember { mutableStateOf(0.dp) }

    // ── 页面内容统一渲染入口 ──
    // AnimatedContent 的当前页与预测性返回的下层预览共用同一套页面分发
    // （预览层复用真实内容：手势中缩小层露出下层页面而非纯色底，
    //   对齐系统预测性返回「露出上一层预览」的形态）。
    // 注意：SaveableStateProvider 由调用方包裹（当前页 / 预览层 key 不同，不冲突）。
    val renderPage: @Composable (Any, Boolean) -> Unit = { target, isPreview ->
        when (target) {
            is KibaSubPage -> when (target) {
            is KibaSubPage.SongDetail -> SongDetailExpandHost(
                sourceRect = expandSourceRect,
                enteredByPush = navForward,
                isActive = subStack.lastOrNull() == target,
                shrinkOnExit = subStack.isEmpty(),
            ) {
                SongDetailScreen(
                    songId = target.songId,
                    scrollBehavior = scrollBehavior,
                    onOpenChart = { songId, difficultyOrdinal ->
                        pushPage(KibaSubPage.ChartDetail(songId, difficultyOrdinal))
                    },
                    onOpenPlayer = { pushPage(KibaSubPage.SongPlayer) },
                )
            }
            is KibaSubPage.SongPlayer -> {
                // 返回下沉时播放页必须压在下层页面之上，否则
                // 一返回就被目标页盖住，下沉动画看不见
                // （注意不能用 AnimatedVisibilityScope.transition 判方向，
                //  那是子转场 Transition<EnterExitState>，与页面无关）
                val playerOnTop = subStack.lastOrNull() != target
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (playerOnTop) 1f else 0f),
                ) {
                    SongPlayerScreen(
                        scrollBehavior = scrollBehavior,
                        onBack = { popPage() },
                    )
                }
            }
            is KibaSubPage.ChartDetail -> ChartDetailScreen(
                songId = target.songId,
                difficultyOrdinal = target.difficultyOrdinal,
                scrollBehavior = scrollBehavior,
                onOpenPreview = { url, t, s, id, img ->
                    pushPage(KibaSubPage.ChartPreview(url, t, s, id, img))
                },
            )
            is KibaSubPage.ChartPreview -> ChartPreviewScreen(
                url = target.url,
                title = target.songTitle,
                subtitle = target.songSubtitle,
                songId = target.songId,
                songImageUrl = target.songImageUrl,
                onBack = { popPage() },
            )
            is KibaSubPage.ChuniSongDetail -> SongDetailExpandHost(
                sourceRect = expandSourceRect,
                enteredByPush = navForward,
                isActive = subStack.lastOrNull() == target,
                shrinkOnExit = subStack.isEmpty(),
            ) {
                ChuniSongDetailScreen(
                    songId = target.songId,
                    scrollBehavior = scrollBehavior,
                    onOpenChart = { songId, difficultyOrdinal ->
                        pushPage(KibaSubPage.ChuniChartDetail(songId, difficultyOrdinal))
                    },
                )
            }
            is KibaSubPage.ChuniChartDetail -> ChuniChartDetailScreen(
                songId = target.songId,
                difficultyOrdinal = target.difficultyOrdinal,
                scrollBehavior = scrollBehavior,
                onOpenPreview = { url, t, s, id, img ->
                    pushPage(KibaSubPage.ChartPreview(url, t, s, id, img))
                },
            )
            is KibaSubPage.Best50 -> Best50Screen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
            )
            is KibaSubPage.ChuniBest -> ChuniBestScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.ChuniSongDetail(songId)) },
            )
            is KibaSubPage.ScoreQuery -> ScoreQueryScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
            )
            is KibaSubPage.Majdata -> MajdataScreen(
                scrollBehavior = scrollBehavior,
                onOpenLogin = { pushPage(KibaSubPage.MajdataLogin) },
                onOpenChart = { chartId -> pushPage(KibaSubPage.MajdataChartDetail(chartId)) },
                onOpenProfile = { username -> pushPage(KibaSubPage.MajdataUserProfile(username)) },
            )
            is KibaSubPage.MajdataLogin -> MajdataLoginScreen(
                scrollBehavior = scrollBehavior,
                onLoginSuccess = { popPage() },
            )
            is KibaSubPage.MajdataChartDetail -> MajdataChartDetailScreen(
                chartId = target.chartId,
                scrollBehavior = scrollBehavior,
                onOpenPlayer = { pushPage(KibaSubPage.SongPlayer) },
                onOpenPreview = { pushPage(KibaSubPage.MajdataChartPreview(target.chartId)) },
            )
            is KibaSubPage.MajdataChartPreview -> MajdataChartPreviewScreen(
                chartId = target.chartId,
                onBack = { popPage() },
            )
            is KibaSubPage.MajdataUserProfile -> MajdataUserProfileScreen(
                username = target.username,
                scrollBehavior = scrollBehavior,
                onOpenChart = { chartId -> pushPage(KibaSubPage.MajdataChartDetail(chartId)) },
            )
            is KibaSubPage.PlateQuery -> PlateQueryScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
            )
            is KibaSubPage.Toolbox -> ToolboxScreen(
                scrollBehavior = scrollBehavior,
                gameType = gameType,
                onOpenRatingCalc = { pushPage(KibaSubPage.RatingCalc) },
                onOpenDxConverter = { pushPage(KibaSubPage.DxConverter) },
                onOpenHotCharts = { pushPage(KibaSubPage.HotCharts) },
                onOpenVersionMap = { pushPage(KibaSubPage.VersionMap) },
                onOpenFriendQuery = { pushPage(KibaSubPage.FriendQuery) },
                onOpenCourseQuery = { pushPage(KibaSubPage.CourseQuery) },
                onOpenGatewayAccount = { pushPage(KibaSubPage.GatewayAccount) },
                onOpenMachineLogin = { WeChatJump.openOfficialAccount(context) },
            )
            is KibaSubPage.RatingCalc -> RatingCalcScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.VersionMap -> VersionMapScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.HotCharts -> HotChartsScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
            )
            is KibaSubPage.FriendQuery -> FriendQueryScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId, chuni ->
                    pushPage(
                        if (chuni) KibaSubPage.ChuniSongDetail(songId)
                        else KibaSubPage.SongDetail(songId)
                    )
                },
            )
            is KibaSubPage.CourseQuery -> CourseQueryScreen(
                scrollBehavior = scrollBehavior,
                chunithm = gameType == GameType.CHUNITHM,
                onOpenSong = { songId, chuni ->
                    pushPage(
                        if (chuni) KibaSubPage.ChuniSongDetail(songId)
                        else KibaSubPage.SongDetail(songId)
                    )
                },
            )
            is KibaSubPage.LlmConfig -> LlmConfigScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.AgentMemory -> AgentMemoryScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.Login -> LoginScreen(
                scrollBehavior = scrollBehavior,
                onLoginSuccess = { popPage() },
            )
            is KibaSubPage.LxnsLogin -> LxnsLoginScreen(
                scrollBehavior = scrollBehavior,
                onLoginSuccess = { popPage() },
            )
            is KibaSubPage.SongGroup -> SongGroupScreen(
                mode = target.mode,
                groupKey = target.key,
                scrollBehavior = scrollBehavior,
                onSongClick = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
                onChuniSongClick = { song ->
                    pushPage(KibaSubPage.ChuniSongDetail(song.song.id))
                },
                showDisplayPicker = if (isPreview) false else songGroupShowDisplayPicker,
                onDismissDisplayPicker = { songGroupShowDisplayPicker = false },
                displayPickerAnchor = songGroupDisplayAnchor,
            )
            is KibaSubPage.DxConverter -> DxConverterScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.MachineUpdate -> MachineUpdateScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.QrImport -> QrImportScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.GatewayAccount -> EasyMaiAccountScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.Favorites -> FavoritesScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { song -> pushPage(KibaSubPage.SongDetail(song.songData.id)) },
                onOpenChuniSong = { chuni ->
                    pushPage(KibaSubPage.ChuniSongDetail(chuni.song.id))
                },
                onOpenPlayer = { pushPage(KibaSubPage.SongPlayer) },
            )
            is KibaSubPage.DeviceScore -> DeviceScoreScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.MaterialMix -> MaterialMixScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.Plugins -> com.kira.kiba.ui.settings.PluginsScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.AvatarCrop -> AvatarCropScreen(onDone = { popPage() })
            is KibaSubPage.About -> AboutScreen(scrollBehavior = scrollBehavior)
            is KibaSubPage.ExtPage -> {
                // 本地扩展宿主页面：内容完全由扩展提供（未授权 / 未知 id 时空占位）
                val extContent = com.kira.kiba.core.host.AppExtensions
                    .extPageContent(target.id)
                if (extContent != null) {
                    // 布局契约：把顶栏实测遮挡量传给插件页（core-host 的
                    // LocalExtPageTopClearance 经双亲委派共享同一实例），
                    // 插件页据此做列表顶部留白——守则「页面顶不进 topbar」
                    CompositionLocalProvider(
                        com.kira.kiba.core.host.AppExtensions.LocalExtPageTopClearance
                            provides topBarClearanceDp,
                    ) {
                        extContent(scrollBehavior)
                    }
                    // 页面关闭注册：插件经 pageCloser 请求返回上一页（宿主 popPage）
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        com.kira.kiba.core.host.AppExtensions.pageCloser = { popPage() }
                        onDispose {
                            com.kira.kiba.core.host.AppExtensions.pageCloser = null
                            // 顶栏可见性复位：游戏页曾置 false，离页后恢复默认，避免
                            // 残留到下一个插件页 / 其它二级页导致顶栏被误置空。
                            com.kira.kiba.core.host.AppExtensions.extPageTopBarVisible.value = true
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
            is KibaSubPage.ListenPlaylist -> PlaylistDetailScreen(
                playlistId = target.playlistId,
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
                onBack = { popPage() },
            )
            is KibaSubPage.ListenAgentPlaylist -> AgentPlaylistDetailScreen(
                playlistId = target.id,
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
            )
            is KibaSubPage.ListenDownloads -> DownloadsScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
            )
        }

        else -> when (target) {
            KibaTab.Songs -> SongsScreen(
                scrollBehavior = scrollBehavior,
                // 搜索展开态由本层持有：展开时整条顶栏让位，关闭后恢复。
                // 预览层恒 false（手势预览不会展开搜索），且回写被屏蔽。
                searchActive = if (isPreview) false else songsSearchActive,
                onSearchActiveChange = { active -> if (!isPreview) songsSearchActive = active },
                gameType = gameType,
                showGroupPicker = if (isPreview) false else songsShowGroupPicker,
                onDismissGroupPicker = { songsShowGroupPicker = false },
                onSongClick = { song ->
                    pushPage(KibaSubPage.SongDetail(song.songData.id))
                },
                onChuniSongClick = { chuni ->
                    pushPage(KibaSubPage.ChuniSongDetail(chuni.song.id))
                },
                onOpenGroup = { mode, key ->
                    pushPage(KibaSubPage.SongGroup(mode, key))
                },
            )
            KibaTab.Agent -> AgentScreen(
                scrollBehavior = scrollBehavior,
                showFunctionPopup = if (isPreview) false else agentShowFunctionPopup,
                onDismissFunctionPopup = { agentShowFunctionPopup = false },
                functionPopupAnchor = agentFunctionAnchor,
                onOpenSong = { songId, game ->
                    pushPage(
                        if (game == KibaAgent.GAME_CHUNITHM) {
                            KibaSubPage.ChuniSongDetail(songId)
                        } else {
                            KibaSubPage.SongDetail(songId)
                        }
                    )
                },
            )
            KibaTab.Listen -> ListenScreen(
                scrollBehavior = scrollBehavior,
                onOpenSong = { songId -> pushPage(KibaSubPage.SongDetail(songId)) },
                onOpenPlaylist = { id -> pushPage(KibaSubPage.ListenPlaylist(id)) },
                onOpenAgentPlaylist = { id -> pushPage(KibaSubPage.ListenAgentPlaylist(id)) },
                onOpenDownloads = { pushPage(KibaSubPage.ListenDownloads) },
            )
            KibaTab.Me -> MeScreen(
                scrollBehavior = scrollBehavior,
                onOpenLogin = { pushPage(KibaSubPage.Login) },
                onOpenLxnsLogin = { pushPage(KibaSubPage.LxnsLogin) },
                onOpenBest50 = { pushPage(KibaSubPage.Best50) },
                onOpenScoreQuery = { pushPage(KibaSubPage.ScoreQuery) },
                onOpenPlateQuery = { pushPage(KibaSubPage.PlateQuery) },
                onOpenFavorites = { pushPage(KibaSubPage.Favorites) },
                // 2.3.0：设置页「查分器工具」组整组迁入账户页查分器组
                onOpenMachineUpdate = { pushPage(KibaSubPage.MachineUpdate) },
                onOpenQrImport = { pushPage(KibaSubPage.QrImport) },
                // 2.6.0：工具箱合并成单入口（站外 + 本地工具都在子页里）
                onOpenToolbox = { pushPage(KibaSubPage.Toolbox) },
                onOpenChuniBest = { pushPage(KibaSubPage.ChuniBest) },
                onOpenMajdata = { pushPage(KibaSubPage.Majdata) },
            )
            KibaTab.Settings -> SettingsScreen(
                scrollBehavior = scrollBehavior,
                onOpenLlmConfig = { pushPage(KibaSubPage.LlmConfig) },
                onOpenAgentMemory = { pushPage(KibaSubPage.AgentMemory) },
                onOpenAbout = { pushPage(KibaSubPage.About) },
                onOpenDeviceScore = { pushPage(KibaSubPage.DeviceScore) },
                onOpenMaterialMix = { pushPage(KibaSubPage.MaterialMix) },
                onOpenPlugins = { pushPage(KibaSubPage.Plugins) },
                onOpenAvatarCrop = { pushPage(KibaSubPage.AvatarCrop) },
            )
        }
        }
    }


    // （density / systemNavBarsHeight / playerSheet 声明已上移到 pushPage 之前 ——
    //   底栏收窄状态机 barCollapse 同样声明在那里，局部函数前向引用限制）

    // sheet 行程兜底：迷你条顶沿 → 屏幕顶沿的像素距离（底栏整栈高度）。
    // 真实值由迷你条的 onGloballyPositioned 注入；这里先给保守估值，
    // 保证首帧拖拽也不会除 0。
    LaunchedEffect(density, systemNavBarsHeight) {
        if (playerSheet.travelPx <= 0f) {
            playerSheet.travelPx = with(density) {
                (systemNavBarsHeight + LiquidNavHeight + 8.dp + 48.dp).toPx()
            }
        }
        if (playerSheet.barHeightPx <= 0f) {
            playerSheet.barHeightPx = with(density) { 48.dp.toPx() }
        }
    }
    // 材质风格 / 液态取景层（区域材质已在函数开头算好，供 pushPage/popPage 用）
    // 液态取景层：与 miuix 的 glassNavBackdrop 并存，任一区域为液态时才注册到内容 Box
    val liquidBackdrop = rememberLiquidLayerBackdrop()
    val navBarHeight = if (navLiquid) LiquidNavHeight else GLASS_NAV_HEIGHT
    val navBarBottomPadding = navBarHeight + systemNavBarsHeight

    // 顶栏与底栏共用的取景层（miuix-blur）
    val glassNavBackdrop = rememberLayerBackdrop()

    // ── 页面顶栏统一渲染入口（主 Scaffold 与预测性返回预览层共用）──
    // 参数化 scrollBehavior / topAppBarState / 开关可交互 / 玻璃取景层：预览层用
    // **独立**的顶栏状态（seed 自 topBarMemory），预览层的测量不会写坏主顶栏的
    // 塌缩状态；预览内容不注册取景层，玻璃顶栏传 null（避免折射出上层页面内容）。
    val pageTopBar: @Composable (Any, ScrollBehavior, TopAppBarState, Boolean, Backdrop?, Boolean) -> Unit =
        { topPage, sb, sabState, switchInteractive, glassBackdrop, hideTopBarForSearch ->
              val sub = topPage as? KibaSubPage
              val topTab = topPage as? KibaTab
              // 4.3.5 曲库国服主题仅曲库主列表页生效：顶栏着色读这个 Local。
              CompositionLocalProvider(
                  SongTheme.LocalActive provides
                      (topTab == KibaTab.Songs && sub == null && SongTheme.LocalEnabled.current),
              ) {
              CompositionLocalProvider(
                  // 顶栏取景层：真·高级材质开启时提供；关于页不再豁免（顶栏同步应用主题）。
                  // 音乐播放页**无条件**提供——播放列表面板打开时顶栏 band 强制柔光玻璃+
                  // （无视材质开关与评分）；按钮材质由 SongDetailTopBarSlot 按
                  // LocalAdvancedMaterialEnabled 分流，仍走用户设定，不受此供给影响。
                  LocalGlassTopAppBarBackdrop provides
                      if (LocalAdvancedMaterialEnabled.current || sub is KibaSubPage.SongPlayer) {
                          glassBackdrop
                      } else {
                          null
                      },
                  // 状态栏栈顶闸门必须在这里也 provide：本函数由「顶栏槽」的 AnimatedContent
                  // 组合（2632），不在页面内容层那个 provide（2822）的作用域内——此前顶栏读到
                  // 的恒是默认 { true }，退场旧页 effect 重启后按封面白字覆盖顶层兜底的主题
                  // 默认色（歌曲详情返回曲库后状态栏卡白字）。用 topPage（本槽 target）实时
                  // 比对当前栈顶：退场旧页失权放弃写入，入场新页正常按封面写。
                  LocalPageIsTop provides { topPage == (subStack.lastOrNull() ?: selectedTab) },
              ) {
                  // ExtPage 顶栏可见性由插件按 route 写入（core-host 双亲委派共享同一 State）：
                  // 游玩页请求全屏沉浸 → false → 置空顶栏；其余页 true → 走正常可折叠顶栏。
                  // 谱面预览两页自带 miuix SmallTopAppBar，恒置空（与历史一致）。
                  val extTopBarHidden = sub is KibaSubPage.ExtPage &&
                      !com.kira.kiba.core.host.AppExtensions.extPageTopBarVisible.value
                  // 曲目页搜索覆盖层展开时，整条顶栏（含按钮）让位：渲染 0 高度占位。
                  // overlay 自己全屏盖住内容并接管返回；关闭后同一状态恢复顶栏。
                  if (hideTopBarForSearch) {
                      Spacer(Modifier.height(0.dp))
                  } else if (sub is KibaSubPage.ChartPreview || sub is KibaSubPage.MajdataChartPreview ||
                      extTopBarHidden
                  ) {
                      // 空占位：外层 padding 顶距归零，页面满屏自管顶栏
                      // （谱面预览两页自带 miuix SmallTopAppBar；插件游玩页全屏沉浸）。
                      Spacer(Modifier.height(0.dp))
                  } else if (sub == null) {
                      // 账户页顶栏是同一套 miuix 顶栏的「换脸」版：昵称 / 副标题 / 右上角头像 /
                      // 刷新按钮迁移，全部压在 KibaTopBar 之上，折叠机制与其余页完全共用。
                      if (topTab == KibaTab.Me) {
                          MeTopBarSlot(
                              gameType = gameType,
                              scrollBehavior = sb,
                              topAppBarState = sabState,
                              onRefresh = {
                                  // 顶栏刷新按当前游戏分流：中二走 ChuniRecordSync，
                                  // 舞萌走原 KibaState.refreshRecords
                                  // 本地扩展宿主优先接管（无扩展注册时恒 false，行为不变）
                                  if (!com.kira.kiba.core.host.AppExtensions.consumeRecordsRefresh(gameType)) {
                                      if (gameType == GameType.CHUNITHM) {
                                          // 必须走应用级作用域：frameScope 是 UI 作用域，
                                          // 离开页面/重组被取消会把同步掐死在半路
                                          ChuniRecordSync.refreshAsync()
                                      } else {
                                          KibaState.refreshRecords()
                                      }
                                  }
                              },
                          )
                      } else {
                      KibaTopBar(
                          title = topTab?.title.orEmpty(),
                          // AI 对话监管要求：仅对话页副标题常驻生成提示（书面语）。
                          // 折叠态高度仅 56dp，副标题会叠字，故折叠态不显示。
                          subtitle = if (topTab == KibaTab.Agent) {
                              "回复由人工智能生成，请甄别"
                          } else {
                              ""
                          },
                          collapsedSubtitle = "",
                          scrollBehavior = sb,
                          // 曲目页「舞萌 / 中二」开关：v4.2.29 起固定在左侧工具栏
                          // （navigationIcon 位）常驻，展开 / 折叠两态都显示、都可点。
                          // 之前是「展开态放 titleTrailing、折叠态放这里」两颗互补切换，
                          // 现在合并成这一颗；底版随按钮材质走（见 KibaGameSwitch）。
                          // 放在左工具栏与大标题行不重叠，不会再出现「透明开关吃掉按钮点击」
                          // 的问题，故 interactive 恒 true、无需 alpha 互补。
                          navigationIcon = if (topTab == KibaTab.Songs) {
                              {
                                  KibaGameSwitch(
                                      current = gameType,
                                      onSelect = { selectGameType(it) },
                                  )
                              }
                          } else {
                              {}
                          },
                          // v4.2.29：展开态大标题行不再重复渲染开关（已挪到左工具栏常驻）
                          titleTrailing = null,
                          actions = {
                              when (topTab) {
                                  KibaTab.Songs -> {
                                      // 曲库刷新已改为曲目页内的 miuix 下拉刷新（PullToRefresh），
                                      // 顶栏不再放刷新按钮：下拉手势触发同一套按当前游戏分流的逻辑，
                                      // 且「正在刷新…」文案与置顶进度卡共用刷新会话信号。
                                      // 排序与归类（舞萌 / 中二节奏共用排序，归类仅舞萌）
                                      KibaSortAction { songsShowGroupPicker = true }
                                      KibaSearchAction { songsSearchActive = true }
                                  }
                                  KibaTab.Agent -> KibaFunctionAction(
                                      modifier = Modifier.kibaGlassMenuAnchor(agentFunctionAnchor),
                                  ) {
                                      // 技能菜单入口与曲目页的排序 / 搜索按钮同处顶栏动作区
                                      agentShowFunctionPopup = true
                                  }
                                  // 账户页不走这里（上面已分流到 MeTopBarSlot：刷新按钮要跟着折叠
                                  // 从左侧迁到右侧，塞不进固定的 actions 槽）
                                  else -> Unit
                              }
                          },
                      )
                      }
                  } else if (sub is KibaSubPage.SongPlayer) {
                      // 播放页复用歌曲详情页魔改顶栏（封面背景 + 歌名/艺术家 + 收藏/分享）。
                      // 播放页内容不挂 nestedScroll，contentOffset 恒 0 → 顶栏永不折叠收窄；
                      // pushPage 已 resetTopBar，从详情页折叠态进入也是展开态。
                      // 换曲随 track.songId 变化自动刷新（切歌时顶栏跟着换封面标题）。
                      // 必须 collectAsState 订阅——读 .value 不会因切歌触发重组，
                      // 顶栏会停留在上一首的封面/标题（AVD 实证）。
                      val playingTrack by SongPlaybackController.state.collectAsState()
                      val playingId = playingTrack.track?.songId
                      // 播放列表面板：展开时顶栏程序化收窄（封面渐隐），标题改「播放列表」、
                      // 副标题改「当前播放: 曲名」；收起恢复歌名 / 艺术家（动画见 SongDetailTopBarSlot）
                      val queuePanelVisible by com.kira.kiba.ui.songplayer.SongPlayerPanelState
                          .queueVisible.collectAsState()
                      if (playingId != null) {
                          val tr = playingTrack.track
                          // 外部曲源（Majdata 自制谱试听：songId 为负数合成 id，曲库查不到）
                          // 标题/副标题/封面全部走 Track 自带值，隐藏收藏 star
                          val external = playingId < 0
                          // 返回按钮方向语义：栈中下一层是「带迷你播放条的页面」时，
                          // 返回动作对用户而言是「收起回那条播放条」→ 画下箭头；
                          // 下一层没有播放条（详情页 / 谱面详情等）→ 常规左向返回箭头。
                          // 播放页打开时必有 track（没有就不会进播放页），所以 tab 页
                          // 只需判断是不是曲目 / 畅听页；畅听系子页走 showsNowPlayingBar 口径。
                          val below = subStack.dropLast(1).lastOrNull() ?: selectedTab
                          val belowHasPlayerBar = when (below) {
                              is KibaTab -> below == KibaTab.Songs || below == KibaTab.Listen
                              is KibaSubPage -> below.showsNowPlayingBar()
                              else -> false
                          }
                          SongDetailTopBarSlot(
                              songId = playingId,
                              scrollBehavior = sb,
                              onBack = { popPage() },
                              backAsDownArrow = belowHasPlayerBar,
                              titleOverride = when {
                                  queuePanelVisible -> "播放列表"
                                  external -> tr?.title
                                  else -> null
                              },
                              subtitleOverride = when {
                                  queuePanelVisible -> "当前播放: ${tr?.title ?: ""}"
                                  external -> tr?.artist
                                  else -> null
                              },
                              externalCovers = if (external) tr?.coverCandidates.orEmpty() else emptyList(),
                              showFavorite = !external,
                              programCollapsed = queuePanelVisible,
                          )
                      } else {
                          KibaTopBar(
                              title = sub.title,
                              scrollBehavior = sb,
                              navigationIcon = { KibaBackAction { popPage() } },
                          )
                      }
                  } else if (sub is KibaSubPage.ListenAgentPlaylist) {
                      // Agent 歌单：封面是模板生成的本地 PNG（file:// Uri），标题 = 歌单名
                      val item = remember(sub.id) { AgentPlaylistStore.get(sub.id) }
                      val candidates = remember(item?.coverPath) {
                          item?.coverPath?.takeIf { it.isNotBlank() }
                              ?.let { listOf(java.io.File(it).toURI().toString()) }
                              .orEmpty()
                      }
                      CollectionTopBarSlot(
                          candidates = candidates,
                          title = item?.name ?: "Agent 歌单",
                          subtitle = item?.let { "${it.ids.size} 首 · Agent 专属歌单" } ?: "",
                          scrollBehavior = sb,
                          onBack = { popPage() },
                      )
                  } else if (sub is KibaSubPage.ListenPlaylist) {
                      // 我的歌单：默认用**第一首曲子的封面**做大图（与歌曲详情页同一套顶栏）
                      val info by produceState<Pair<String, Int>?>(null, sub.playlistId) {
                          value = withContext(Dispatchers.IO) {
                              runCatching {
                                  val dao = com.kira.kiba.core.db.AppDataBase.getInstance().playlistDao()
                                  val pl = dao.getById(sub.playlistId)
                                  val refs = dao.observeSongs(sub.playlistId).first()
                                  (pl?.name ?: "歌单") to (refs.firstOrNull()?.songId ?: -1)
                              }.getOrNull()
                          }
                      }
                      val firstId = info?.second ?: -1
                      CollectionTopBarSlot(
                          candidates = remember(firstId) {
                              if (firstId > 0) coverCandidateUrls(firstId, "") else emptyList()
                          },
                          title = info?.first ?: "歌单",
                          subtitle = if (firstId > 0) "点击曲目即可试听" else "空歌单",
                          scrollBehavior = sb,
                          onBack = { popPage() },
                      )
                  } else if (sub is KibaSubPage.Favorites) {
                      // 收藏：大图用**当前游戏的第一首收藏曲**封面（切游戏时跟着换）
                      val favGame = remember { SpUtil.getGameType() }
                      val favIds = remember(favGame) { SpUtil.getFavIds(favGame) }
                      val firstId = remember(favIds) { favIds.firstOrNull()?.toIntOrNull() ?: -1 }
                      CollectionTopBarSlot(
                          candidates = remember(firstId) {
                              if (firstId > 0) coverCandidateUrls(firstId, "") else emptyList()
                          },
                          title = "我的收藏",
                          subtitle = "已收藏 ${favIds.size} 首",
                          scrollBehavior = sb,
                          onBack = { popPage() },
                      )
                  } else if (sub is KibaSubPage.SongDetail) {
                      // 歌曲详情页魔改顶栏：封面背景 + 歌名/艺术家 + 收藏 star（详见 SongDetailTopBar）
                      SongDetailTopBarSlot(
                          songId = sub.songId,
                          scrollBehavior = sb,
                          onBack = { popPage() },
                      )
                  } else if (sub is KibaSubPage.MajdataChartDetail) {
                      // Majdata 自制谱详情页顶栏：同歌曲详情页大封面（Majdata 直链封面，
                      // 标题=曲名、副标题=曲师，隐藏收藏 star），对齐歌曲详情页观感
                      MajdataChartTopBarSlot(
                          chartId = sub.chartId,
                          scrollBehavior = sb,
                          onBack = { popPage() },
                      )
                  } else if (sub is KibaSubPage.ChuniSongDetail) {
                      // 中二节奏歌曲详情页顶栏：封面背景 + 歌名/艺术家 + 收藏 star（不支持分享）
                      ChuniSongDetailTopBarSlot(
                          songId = sub.songId,
                          scrollBehavior = sb,
                          onBack = { popPage() },
                      )
                  } else {
                      KibaTopBar(
                          title = sub.title,
                          scrollBehavior = sb,
                          navigationIcon = { KibaBackAction { popPage() } },
                          actions = {
                              if (sub is KibaSubPage.ScoreQuery) {
                                  KibaRefreshAction { KibaState.refreshRecords() }
                              }
                              if (sub is KibaSubPage.SongGroup) {
                                  // 分组子页「显示方式」菜单入口（列表 / 网格 3·4 列）
                                  KibaDisplayAction(
                                      modifier = Modifier.kibaGlassMenuAnchor(songGroupDisplayAnchor),
                                  ) { songGroupShowDisplayPicker = true }
                              }
                              if (sub is KibaSubPage.ChartDetail) {
                                  // 分享谱面详情图（保存相册 / 分享给好友）
                                  ShareImageAction(
                                      fileName = ShareService.defaultName(
                                          "chart_${sub.songId}_${sub.difficultyOrdinal}"
                                      ),
                                      build = {
                                          ShareService.buildChartPng(
                                              context,
                                              sub.songId,
                                              sub.difficultyOrdinal,
                                          )
                                      },
                                  )
                              }
                          },
                      )
                  }
              }
              }
        }

    // ── 底栏统一渲染入口（主 Scaffold 与预测性返回预览层共用）──
    // tab = 当前高亮的 Tab（预览层传返回目标），sub = 二级页（null 即 Tab 级底栏）。
    // 切 Tab 回调仍写外层 selectedTab：预览层不接受触摸，不会误触发。
    /**
     * 底栏底部遮罩：盖在页面内容与底栏胶囊之间的整块底栏区域。
     *
     * - 渐隐（所有材质）：内容向屏幕底缘逐渐沉入主题底色（[MiuixTheme.colorScheme.surface]
     *   即页面背景色）。渐变 stops 与顶栏（GlassTopAppBar advancedGlass 上缘蒙版）
     *   **完全镜像对齐**：顶栏 0.00→0.40 / 0.30→0.12 / 1.00→透明，
     *   这里 0.00→透明 / 0.70→0.12 / 1.00→0.40——同一组过渡曲线的镜像，
     *   上下缘观感完全一致（v3.9.0 对齐要求）；
     * - 渐进模糊（[progressive] = 真·高级材质开启，柔光玻璃+ 与液态玻璃都生效）：
     *   在渐隐之上叠加纹理渐进模糊，越靠近屏幕底缘越模糊（[ProgressiveBlur.Bottom]），
     *   curve 与顶栏 band（TopBarProgressiveGradient，0.25）同值，blurRadius 同为 80f。
     *   运行时不支持着色器的设备自动只保留渐隐。
     */
    @Composable
    fun BottomBarEdgeMask(
        backdrop: Backdrop?,
        progressive: Boolean,
        modifier: Modifier = Modifier,
    ) {
        // 4.3.5 曲库国服主题：下侧渐隐改品红（与顶栏 band / 液态上缘蒙版同源），
        // 渐进模糊材质照旧叠加。
        val fadeColor = if (SongTheme.LocalActive.current) {
            SongTheme.Tint
        } else {
            MiuixTheme.colorScheme.surface
        }
        val blurActive = progressive && backdrop != null && isRuntimeShaderSupported()
        val blurColors = if (blurActive) {
            BlurDefaults.blurColors(
                blendColors = listOf(BlendColorEntry(fadeColor.copy(alpha = 0.2f))),
            )
        } else {
            null
        }
        Box(
            modifier = modifier
                .then(
                    if (blurActive) {
                        Modifier.progressiveTextureBlur(
                            backdrop = backdrop!!,
                            shape = RectangleShape,
                            gradient = ProgressiveBlur.Bottom.copy(curve = 0.3f),
                            blurRadius = 80f,
                            colors = blurColors!!,
                        )
                    } else {
                        Modifier
                    },
                )
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Transparent,
                                0.35f to fadeColor.copy(alpha = 0.30f),
                                0.70f to fadeColor.copy(alpha = 0.62f),
                                1.00f to fadeColor.copy(alpha = 0.92f),
                            ),
                        ),
                    )
                },
        )
    }

    val pageBottomBar: @Composable (KibaTab, KibaSubPage?) -> Unit = { tab, sub ->
              // 4.3.5：底栏渐隐着色仅曲库主列表页生效。
              CompositionLocalProvider(
                  SongTheme.LocalActive provides
                      (tab == KibaTab.Songs && sub == null && SongTheme.LocalEnabled.current),
              ) {
              if (sub == null) {
                  val playerState = rememberPlayerBarSnapshot()
                  // 底栏导航项与切页回调：两套材质共用同一份数据，只换渲染控件
                  // Kiba 页用产品 Logo（按亮/暗色整体重着色：亮色黑、暗色白）
                  val darkTheme = isSystemInDarkTheme()
                  // 收窄态控件高（48dp）——遮罩层与 mini 槽共用，声明在 bottomBar 槽
                  // 开头（BottomBarEdgeMask 在 Column 之前就要读）
                  fun collapseControlPx(): Float = with(density) { BarCollapsePolicy.CONTROL_DP.dp.toPx() }
                  // 展开态导航栏固有高：mini 槽 / 导航槽 / 渐隐遮罩共用，声明前置
                  var navFullHeightPx by remember { mutableIntStateOf(0) }
                  // 迷你条展开态自然高（液态 64dp / 柔光 58dp，实测）：收窄压矮插值起点，
                  // 渐隐遮罩层的收缩量也由它推导
                  var miniNaturalPx by remember { mutableIntStateOf(0) }
                  // Kiba 页产品 Logo：裁掉 adaptive-icon 留白并铺满 + 膨胀增粗 + 主题染色，
                  // 让它在 28dp 槽位里与其它线性图层级一致（详见 buildTintedNavLogo）。
                  val kibaLogoPainter = remember(darkTheme) { buildTintedNavLogo(context, darkTheme) }
                  // 两套底栏共用同一份目的地数据：官方 GlassNavigationItem 不支持 Painter 图标，
                  // Kiba tab 的位图 Logo 只有液态底栏（Kiba 自有类型）能渲染；柔光底栏用官方 AiScan。
                  val navDestinations = tabs.map { tab ->
                      if (tab == KibaTab.Agent) {
                          LiquidNavigationItem(
                              icon = MiuixIcons.KibaLogo, // 柔光底栏用；液态底栏 logo painter 优先
                              label = tab.title,
                              iconPainter = kibaLogoPainter,
                          )
                      } else {
                          LiquidNavigationItem(icon = tabIcon(tab), label = tab.title)
                      }
                  }
                  val glassNavItems = navDestinations.map {
                      top.yukonga.miuix.kmp.glass.GlassNavigationItem(
                          icon = it.icon,
                          label = it.label,
                          contentDescription = it.contentDescription,
                      )
                  }
                  // miuix 玻璃（柔光玻璃+ / 毛玻璃 / 轻透磨砂 / 关高级材质回落）的收窄态
                  // 单格控件：glassPanel 自绘玻璃方 + glyph —— 官方 GlassNavigationBar 的
                  // 选中指示泡关不掉（外部库），单格下指示泡就是一整块「浮标」，必须自绘。
                  // 材质参数与迷你条（NowPlayingBar）完全同源：puredThinGlass + Float 阴影。
                  @Composable fun CompactGlassCell(
                      icon: androidx.compose.ui.graphics.vector.ImageVector,
                      tint: Color,
                      onClick: () -> Unit,
                  ) {
                      val isDark = isSystemInDarkTheme()
                      // 4.3.11 曲库国服主题：收窄态单格玻璃方也跟随主题染色（换色不换质），
                      // 与展开态 GlassNavigationBar / 液态底栏同口径。本 lambda 处于
                      // pageBottomBar 的 LocalActive provide 作用域内，仅曲库主列表页为 true，
                      // 切页自动回落原材质。图标 tint 保持各自 tab 色（不染白，用户要求）。
                      val songThemed = SongTheme.LocalActive.current
                      val material = remember(isDark, songThemed) {
                          val base = GlassMaterials.puredThinGlass(isDark)
                          if (songThemed) SongTheme.tintedGlassMaterial(base, SongTheme.Tint) else base
                      }
                      val stroke = remember(isDark) { GlassEdgeStrokes.forTheme(isDark) }
                      // v4.2.10：shape 必须 remember 固定身份。此前每次重组新建
                      // GlassShape(29.dp)，glassPanel 元素判等失败 → invalidateDrawCache
                      // → 整套取景重录，收窄态左键视觉微抖（与 NowPlayingBar shape 同口径）。
                      val shape = remember { GlassShape(29.dp) }
                      Box(
                          modifier = Modifier
                              .fillMaxSize()
                              .glassPanel(
                                  backdrop = glassNavBackdrop,
                                  shape = shape,
                                  style = GlassDefaults.Style,
                                  material = material,
                                  stroke = stroke,
                                  shadow = GlassShadows.Float,
                                  shading = false,
                              )
                              .clickable(onClick = onClick),
                          contentAlignment = Alignment.Center,
                      ) {
                          Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                      }
                  }
                  val onSelectTab: (Int) -> Unit = { index ->
                      val target = tabs.getOrElse(index) { selectedTab }
                      if (target != selectedTab) {
                          // 切 Tab = 进新页面：目标页残留状态清掉，列表回顶 + 顶栏展开
                          // （同样必须用 pageKey() 字符串，否则匹配不到已保存的状态）
                          pageStateHolder.removeState(pageKey(target))
                          topBarMemory.remove(pageKey(target))
                          // 顶栏按钮唤起的弹层跨 Tab 收起，避免切回来时菜单凭空复现
                          agentShowFunctionPopup = false
                          selectedTab = target
                          // 切 Tab：收窄态复位（新页面从两行开始）
                          barCollapse.expand()
                          resetTopBar()
                      }
                  }
                  Box(modifier = Modifier.fillMaxWidth()) {
                      // ── 底栏底部遮罩（屏幕下缘起）：盖在页面内容与底栏胶囊之间 ──
                      // 所有材质：内容向屏幕底缘渐隐进主题底色；真·高级材质（液态 / 柔光）
                      // 叠加渐进模糊。v3.9.0：渐隐 stops 与渐进模糊 curve 均与顶栏
                      // 上缘蒙版（柔光+）/ 皮肤蒙版（液态）完全镜像对齐。
                      // 画在 bottomBar 槽内（取景层子树之外），采样页面内容不会成环；
                      // 高度 = 底栏整块区域（matchParentSize），不改变 Scaffold 测量。
                      // 收窄时遮罩层跟随底栏收窄（高度从整栈收缩到「导航行+模糊余量」，
                      // 仍贴屏幕底边），layout 相位逐帧生效。
                      Box(modifier = Modifier.matchParentSize()) {
                          BottomBarEdgeMask(
                              backdrop = glassNavBackdrop,
                              // 标准 miuix 顶栏皮肤下全局渐进模糊降级为纯渐隐：
                              // 底栏遮罩关掉渐进模糊，与标准状态栏的纯渐隐观感匹配。
                              progressive = advancedMaterial && !standardTopBarSkin(),
                              modifier = Modifier
                                  .fillMaxWidth()
                                  .layout { measurable, constraints ->
                                      val pV = BarCollapsePolicy.progress(barCollapse.miniVertical)
                                      val total = constraints.maxHeight.toFloat()
                                      // 收窄态迷你行整个空壳化（迷你条已下沉进导航行）：
                                      // 渐隐带从「迷你行+导航行」收缩到「导航行+模糊余量」，
                                      // 随纵向弹簧同步过渡（迷你条下沉与遮罩收缩同一节拍）
                                      val navH = navFullHeightPx.takeIf { it > 0 }
                                          ?: with(density) { LiquidNavHeight.roundToPx() }
                                      val target = navH + with(density) { 24.dp.roundToPx() }
                                      val targetH = BarCollapsePolicy
                                          .lerp(total, target.toFloat(), pV)
                                          .roundToInt()
                                          .coerceAtLeast(0)
                                      val placeable = measurable.measure(
                                          Constraints(
                                              minWidth = constraints.maxWidth,
                                              maxWidth = constraints.maxWidth,
                                              minHeight = targetH,
                                              maxHeight = targetH,
                                          ),
                                      )
                                      // ⚠️ 节点必须报告整栈高度（constraints.maxHeight），不能报告
                                      // 收缩后的 targetH：渐隐带子内容底边贴屏幕底，会伸出收缩节点
                                      // 的下边界，而子树里的 RenderEffect 离屏 graphicsLayer（miuix
                                      // 渐进模糊）合成时被父节点边界裁掉——无迷你条收窄态收缩量只有
                                      // (systemNavBars − 24dp) ≈ 2dp，表现为最底部一条既无模糊也无
                                      // 渐隐的硬边漏底。报告整栈高度后节点边界罩住全部绘制区域；
                                      // 渐隐带的收缩观感仍由子内容的固定测量高 + 底部对齐决定，不变。
                                      layout(constraints.maxWidth, constraints.maxHeight) {
                                          placeable.place(0, total.roundToInt() - targetH)
                                      }
                                  },
                          )
                      }
                  // AM 式下沉：上拖迷你条展开播放页 sheet 时，底栏整栈随同一进度
                  // 向下平移沉出屏幕（透过半透明卡片可见），graphicsLayer 逐帧位移不重组
                  var bottomStackPx by remember { mutableIntStateOf(0) }
                  Column(
                      modifier = Modifier
                          .fillMaxWidth()
                          // 底栏左右留白与柔光玻璃+（24dp）对齐：两套材质的长宽完全一致，
                          // 切换材质时页面布局零跳动。
                          .padding(start = 24.dp, end = 24.dp, bottom = systemNavBarsHeight)
                          .onSizeChanged { bottomStackPx = it.height }
                          .graphicsLayer {
                              translationY = playerSheet.effectiveProgress
                                  .coerceIn(0f, 1f) * bottomStackPx
                          },
                  ) {
                      // ═══ 底栏收窄（AM++ iOS 底栏动画）═══
                      // 收窄 = 三个控件一列：左胶囊（当前页 tag，高亮）+ 中迷你条 +
                      // 右脱离账户控件，底边同线。容器高度钉死在展开态 —— Scaffold
                      // 内容 padding 不随动画变；全部运动在 layout/draw 相位，零重组。
                      // 迷你播放条在主页**五个 Tab** 恒显示（正在播放即可），各页自行
                      // 让位（Songs/Listen 走各自 bottomExtra；Agent 输入栏 / Me /
                      // Settings 走 pageContentPadding 垫高）。
                      val hasMini = playerState.track != null
                      // 脱离控件的目标页：账户 tab（主线口径：右侧按钮 = 账户页）
                      val detachedTab = KibaTab.Me
                      val detachedIndex = tabs.indexOf(detachedTab)
                      // 收窄态覆盖层组合门控：progress > 0.5 才组合（compactInteractive 口径，
                      // 展开态绝不能拦截导航点按）。每次跨越只重组一次，alpha 仍走 draw 相位。
                      val compactComposed by remember {
                          derivedStateOf { barCollapse.progress > 0.5f }
                      }
                      // 展开态几何测量（冻结：收窄动画期间坐标已是胶囊尺寸，不更新避免反馈）
                      var navRowWidthPx by remember { mutableIntStateOf(0) }
                      val gapPx = with(density) { BarCollapsePolicy.GAP_DP.dp.toPx() }
                      // 收窄态三控件同高（AM++ 口径 CONTROL = MINI 高）：48dp，比展开
                      // 底栏矮 → 收窄态整行高度下降、底边对齐下沉，互相平行。
                      fun controlPx(): Float = collapseControlPx()
                      fun navFullHeight(): Float =
                          (navFullHeightPx.takeIf { it > 0 }?.toFloat()
                              ?: with(density) { LiquidNavHeight.toPx() })
                      fun rowWidthOf(maxWidth: Int): Float =
                          navRowWidthPx.takeIf { it > 0 }?.toFloat() ?: maxWidth.toFloat()
                      // 中性 glyph 色（未高亮的 tag），与液态底栏 unselectedTint 同口径
                      val neutralTint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)

                      if (hasMini) {
                      // ── 迷你条槽：横向让位（边距按收窄宽度+gap lerp）+ 纵向下沉
                      // （错峰弹簧 + sink 过冲），全部 layout/draw 相位；zIndex 高于
                      // 导航栏 —— 下沉进同一行时浮在玻璃底板之上 ──
                      Box(
                          Modifier
                              .zIndex(1f)
                              .fillMaxWidth()
                              .layout { measurable, constraints ->
                                  val capW = controlPx()
                                  val f = BarCollapsePolicy.sprungFraction(barCollapse.miniHorizontal)
                                  val start = BarCollapsePolicy.miniStartMargin(0f, capW, gapPx, f)
                                  val end = BarCollapsePolicy.miniEndMargin(0f, capW + gapPx, f)
                                  val width = (constraints.maxWidth - start - end)
                                      .roundToInt().coerceAtLeast(0)
                                  // 纵向压矮（AM++ 收窄态：迷你条 = 控件行高）：随纵向弹簧把
                                  // 高度约束从自然高插值到控件高；槽 report 恒为自然高 ——
                                  // Column 总高不随动画变，页面零跳动。内容在槽内底对齐，
                                  // 下沉后底边与两侧控件同线。
                                  val pV = BarCollapsePolicy.progress(barCollapse.miniVertical)
                                  val natural = miniNaturalPx.takeIf { it > 0 }
                                      ?: with(density) { LiquidNowPlayingBarHeight.toPx().roundToInt() }
                                  val maxH = if (pV <= 0f) {
                                      natural
                                  } else {
                                      BarCollapsePolicy.lerp(
                                          natural.toFloat(), controlPx(), pV,
                                      ).roundToInt()
                                  }
                                  val placeable = measurable.measure(
                                      Constraints(
                                          minWidth = width,
                                          maxWidth = width,
                                          minHeight = 0,
                                          maxHeight = maxH,
                                      ),
                                  )
                                  if (pV <= 0f && placeable.height > 0) {
                                      miniNaturalPx = placeable.height
                                  }
                                  layout(constraints.maxWidth, natural) {
                                      placeable.place(
                                          start.roundToInt(),
                                          natural - placeable.height,
                                      )
                                  }
                              }
                              .graphicsLayer {
                                  val travel = gapPx + navFullHeight()
                                  translationY = travel * BarCollapsePolicy.progress(barCollapse.miniVertical) +
                                      BarCollapsePolicy.miniSinkOvershoot(
                                          with(density) { 4.dp.toPx() },
                                          MiniSinkOvershoot,
                                          barCollapse.miniVertical,
                                      ) -
                                      // sheet 上滑展开时反向抵消整栈下沉：卡片是从迷你条
                                      // 原位（travelPx..+barHeightPx）生长的，状态卡必须
                                      // 视觉钉在原位被卡片原位罩住（AM「迷你条变成卡片」），
                                      // 否则它随整栈沉走、与生长中的卡片脱节露馅。
                                      // draw 相位位移，逐帧零重组。
                                      playerSheet.effectiveProgress.coerceIn(0f, 1f) * bottomStackPx
                                  // sheet 一组合，真迷你条**立即**隐藏，把视觉整个交给从
                                  // 它原位长出、逐像素同构的卡片内镜像（NowPlayingBarContent）。
                                  // 不能用 1-p 渐隐：起跳前段真身与镜像同时半亮，液态玻璃很透
                                  // 会直接透出底下这个真迷你条的封面/文字/播放键 → 重影露馅
                                  //（用户实证「液态太透看到原本控件」「玻璃底板揭露不是迷你
                                  // 控件接手」）。瞬时隐藏靠「卡片原位罩住 + 镜像逐像素同构」
                                  // 保证无缝；收起卸载瞬间镜像与真身同构交接，同样无跳变。
                                  alpha = if (playerSheet.composed) 0f else 1f
                              },
                      ) {
                      // 「正在播放」悬浮底栏：曲目页 / 听页。放在 bottomBar 槽（取景层子树外）
                      // 而非页面内容里，玻璃采样不会成环。
                      // SOFT 与未开启真·高级材质时**完全同一套控件**（miuix glass，无背景板），
                      // LIQUID 才切到独立的液态玻璃实现。（hasMini 已含此条件，直接渲染）
                          if (navLiquid) {
                              LiquidNowPlayingBar(
                                  state = playerState,
                                  backdrop = liquidBackdrop,
                                  // 点按 = 线性匀速展开 sheet（模拟拖拽的恒速手感，
                                  // 与上拖进入对齐）；详情页「播放乐曲」仍走路由进播放页
                                  onOpenPlayer = { barCollapse.expand(); playerSheet.openLinear() },
                                  // 上拖 = 跟手展开 sheet
                                  onExpandDrag = { barCollapse.expand(); playerSheet.dragBy(it) },
                                  onExpandSettle = { playerSheet.settle(it) },
                                  // 收窄态封面随行压矮略微缩小（AM++ 视觉，draw 相位零重组）
                                  coverScale = {
                                      androidx.compose.ui.util.lerp(
                                          1f, 0.82f,
                                          BarCollapsePolicy.progress(barCollapse.miniVertical),
                                      )
                                  },
                                  // 实测迷你条顶沿在根坐标中的 Y = sheet 面板行程
                                  //（迷你条顶沿 → 屏幕顶沿）。sheet 激活期间条正被
                                  // 下沉位移，冻结测量避免反馈。
                                  modifier = Modifier.onGloballyPositioned {
                                      if (!playerSheet.dragging &&
                                          playerSheet.progress.value <= 0.0001f &&
                                          barCollapse.progress < 0.01f
                                      ) {
                                          playerSheet.travelPx = it.positionInRoot().y
                                          if (it.size.height > 0) {
                                              playerSheet.barHeightPx = it.size.height.toFloat()
                                          }
                                          if (it.size.width > 0) {
                                              playerSheet.barWidthPx = it.size.width.toFloat()
                                          }
                                      }
                                  },
                              )
                          } else {
                              NowPlayingBar(
                                  state = playerState,
                                  backdrop = glassNavBackdrop,
                                  // 点按 = 线性匀速展开 sheet（模拟拖拽的恒速手感，
                                  // 与上拖进入对齐）；详情页「播放乐曲」仍走路由进播放页
                                  onOpenPlayer = { barCollapse.expand(); playerSheet.openLinear() },
                                  // 上拖 = 跟手展开 sheet
                                  onExpandDrag = { barCollapse.expand(); playerSheet.dragBy(it) },
                                  onExpandSettle = { playerSheet.settle(it) },
                                  // 收窄态封面随行压矮略微缩小（AM++ 视觉，draw 相位零重组）
                                  coverScale = {
                                      androidx.compose.ui.util.lerp(
                                          1f, 0.82f,
                                          BarCollapsePolicy.progress(barCollapse.miniVertical),
                                      )
                                  },
                                  // 实测迷你条顶沿在根坐标中的 Y = sheet 面板行程
                                  modifier = Modifier.onGloballyPositioned {
                                      if (!playerSheet.dragging &&
                                          playerSheet.progress.value <= 0.0001f &&
                                          barCollapse.progress < 0.01f
                                      ) {
                                          playerSheet.travelPx = it.positionInRoot().y
                                          if (it.size.height > 0) {
                                              playerSheet.barHeightPx = it.size.height.toFloat()
                                          }
                                          if (it.size.width > 0) {
                                              playerSheet.barWidthPx = it.size.width.toFloat()
                                          }
                                      }
                                  },
                              )
                          }
                          // Spacer 不能放进上面的 Box（Box 子节点重叠布局，间距失效
                          // —— 展开态迷你条与导航栏贴死、收窄行程也被它污染），必须
                          // 放在 mini 槽与导航槽之间作为 Column 的兄弟节点。
                      }
                      Spacer(Modifier.height(8.dp))
                      }
                      // ── 收窄层容器：导航槽与收窄覆盖层**平级**（高度恒 = 导航栏固有高）。
                      // 覆盖层必须拿到整行 constraints 才能算左胶囊 / 右账户的行内几何；
                      // 若放进导航槽内部，会被槽的固定胶囊约束一起压扁（账户控件错位
                      // 到左端、当前页 glyph 被账户控件盖住——真机踩过的坑）。
                      Box(modifier = Modifier.fillMaxWidth()) {
                      // ── 导航栏槽：layout 相位动画 —— 宽度从全行收到左端方形胶囊
                      //（起点锚定左缘，只有终点边移动），底边恒钉在展开底栏的底边。
                      // 展开态自然测量校准固有高度（glass 导航栏无解析值），
                      // 槽高恒 report 固有值 → Column 总高不随动画变，页面零跳动。──
                      Box(
                          Modifier
                              .fillMaxWidth()
                              .layout { measurable, constraints ->
                                  val p = BarCollapsePolicy.progress(barCollapse.progress)
                                  if (p <= 0.0001f) {
                                      // 展开态：自然测量（固有高首帧由此校准进 navFullHeightPx）
                                      val placeable = measurable.measure(constraints)
                                      val h = navFullHeightPx.takeIf { it > 0 } ?: placeable.height
                                      layout(constraints.maxWidth, h) { placeable.place(0, 0) }
                                  } else {
                                      val navH = navFullHeight()
                                      val geom = collapseGeometry(
                                          p = p,
                                          rowWidthPx = rowWidthOf(constraints.maxWidth),
                                          navFullHeightPx = navH,
                                          controlPx = controlPx(),
                                          gapPx = gapPx,
                                          tabsCount = tabs.size,
                                      )
                                      val placeable = measurable.measure(
                                          Constraints(
                                              minWidth = geom.capsuleWidth.roundToInt().coerceAtLeast(1),
                                              maxWidth = geom.capsuleWidth.roundToInt().coerceAtLeast(1),
                                              minHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                              maxHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                          ),
                                      )
                                      layout(constraints.maxWidth, navH.roundToInt()) {
                                          placeable.place(0, geom.top.roundToInt())
                                      }
                                  }
                              }
                              .onGloballyPositioned { coords ->
                                  // 固有高校准：只在展开态更新（收窄后坐标已是胶囊尺寸）
                                  if (barCollapse.progress < 0.01f && coords.size.height > 0) {
                                      navFullHeightPx = coords.size.height
                                  }
                              },
                      ) {
                      // Termux Ultra 悬浮底栏：左右各 24dp 内缩成浮动胶囊，贴系统导航栏上边缘
                      if (navLiquid) {
                          // 液态分支整块交叉淡出：压扁的本体在 48dp 窄形状下液态
                          // 高光 / lens 会渲染出竖线 artifact（真机实测），且内部固定
                          // 54dp 高不服从压矮约束 —— 收窄胶囊改由下方单格导航栏接管。
                          Box(
                              Modifier.graphicsLayer {
                                  alpha = BarCollapsePolicy.expandedContentAlpha(barCollapse.progress)
                              },
                          ) {
                          LiquidNavigationBar(
                              items = navDestinations,
                              selectedIndex = tab.ordinal,
                              onSelect = onSelectTab,
                              backdrop = liquidBackdrop,
                              height = LiquidNavHeight,
                              // 多彩选中态：每个 tab 选中时各自的颜色（液态玻璃导出层同步取色）
                              selectedColors = tabs.map { tabAccentColor(it, darkTheme) },
                          )
                          }
                      } else {
                          // miuix glass 导航栏无法单独淡出 glyph：整块交叉淡出，
                          // 收窄态胶囊由下方同材质单格导航栏接管（AM++ 同款交接窗口）
                          Box(
                              Modifier.graphicsLayer {
                                  alpha = BarCollapsePolicy.expandedContentAlpha(barCollapse.progress)
                              },
                          ) {
                          GlassNavigationBar(
                              items = glassNavItems,
                              selectedIndex = tab.ordinal,
                              onSelect = onSelectTab,
                              backdrop = glassNavBackdrop,
                              // insets 已由外层 Column 的 bottom = systemNavBarsHeight 处理，
                              // 官方默认还会再叠一层导航栏 insets → 底栏双重变高，必须关掉。
                              defaultWindowInsetsPadding = false,
                              // 多彩选中态：selectedColor 只作用于当前选中的那一项，
                              // 未选中项继续走默认中性色——即「选中变色、每 tab 不同色」。
                              selectedColor = tabAccentColor(tab, darkTheme),
                              // 4.3.8 曲库国服主题：底栏玻璃底版本体色染成品红（三层 blend
                              // mode / blur 保留，换色不换质）。LocalActive 仅曲库主列表页为 true，
                              // 切到子页 / 其他 tab 自动回落官方默认材质，恢复正常颜色。
                              material = if (SongTheme.LocalActive.current) {
                                  SongTheme.tintedGlassMaterial(
                                      GlassNavigationBarDefaults.material(),
                                      SongTheme.Tint,
                                  )
                              } else {
                                  GlassNavigationBarDefaults.material()
                              },
                          )
                          }
                      }
                      }

                      // ── 收窄态覆盖层（progress > 0.5 才组合；alpha 走 draw 相位）──
                      if (compactComposed) {
                          // 左胶囊的「脸」：选中 tab 的 glyph（accent 高亮）；当前页即
                          // 账户 tab 时回退第一个 tab 的 glyph 且中性色（AM++ CompactSelectionGlyph 口径）
                          val compactTab = if (tab == detachedTab) tabs.first() else tab
                          val compactTint =
                              if (tab == detachedTab) neutralTint else tabAccentColor(tab, darkTheme)
                          // 收窄胶囊几何（glyph 覆盖层与点按层共用）。navFullHeightPx
                          // 传固有高：AM++ top 公式（居中 + 下沉），p=1 底边对齐展开底边。
                          fun compactGeom(constraints: Constraints) = collapseGeometry(
                              p = BarCollapsePolicy.progress(barCollapse.progress),
                              rowWidthPx = rowWidthOf(constraints.maxWidth),
                              navFullHeightPx = navFullHeight(),
                              controlPx = controlPx(),
                              gapPx = gapPx,
                              tabsCount = tabs.size,
                          )
                          // 左胶囊：单格导航栏接管（自带玻璃方 + accent glyph 高亮）。
                          // fillMaxWidth + report 固有高：拿到整行约束、不撑高容器。
                          Box(
                              Modifier
                                  .fillMaxWidth()
                                  .layout { measurable, constraints ->
                                      val geom = compactGeom(constraints)
                                      val placeable = measurable.measure(
                                          Constraints(
                                              minWidth = geom.capsuleWidth.roundToInt().coerceAtLeast(1),
                                              maxWidth = geom.capsuleWidth.roundToInt().coerceAtLeast(1),
                                              minHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                              maxHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                          ),
                                      )
                                      layout(constraints.maxWidth, navFullHeight().roundToInt()) {
                                          placeable.place(0, geom.top.roundToInt())
                                      }
                                  }
                                  .graphicsLayer {
                                      alpha = BarCollapsePolicy.compactContentAlpha(barCollapse.progress)
                                  },
                              contentAlignment = Alignment.Center,
                          ) {
                              if (navLiquid) {
                                  // 液态：单格 LiquidNavigationBar 接管左胶囊 —— 自带玻璃方 +
                                  // accent glyph（当前页 tag 高亮），48dp 方形下液态效果干净，
                                  // 与右端账户控件同材质同高
                                  LiquidNavigationBar(
                                      // 收窄态只显示图标不显示文字（AM++ 口径）：去 label
                                      items = listOf(
                                          navDestinations[tabs.indexOf(compactTab).coerceAtLeast(0)]
                                              .copy(label = null),
                                      ),
                                      selectedIndex = 0,
                                      // 点左胶囊 = 展开回两行（行为挂在单格自身的 onSelect，
                                      // 内部 clickable 会消费点击 —— 外层 tap 层收不到）
                                      onSelect = { barCollapse.expand() },
                                      backdrop = liquidBackdrop,
                                      height = with(density) { BarCollapsePolicy.CONTROL_DP.dp },
                                      selectedColors = listOf(compactTint),
                                      // 收窄态不显示导航轨浮标（AM++ 口径）
                                      showIndicator = false,
                                      // 单格恒回调：selectedIndex 恒 0，默认「同 index
                                      // 不回调」会让 onSelect 永远不触发（点击失效）
                                      alwaysFireOnSelect = true,
                                  )
                              } else {
                                  // miuix 玻璃（柔光玻璃+ / 毛玻璃 / 轻透磨砂 / 关闭真·高级
                                  // 材质回落）：glassPanel 自绘玻璃方 + accent glyph
                                  // （官方 GlassNavigationBar 的指示泡关不掉 —— 外部库）
                                  CompactGlassCell(
                                      icon = navDestinations[tabs.indexOf(compactTab).coerceAtLeast(0)].icon,
                                      tint = compactTint,
                                      // 点左胶囊 = 展开回两行（行为挂自绘 clickable）
                                      onClick = { barCollapse.expand() },
                                  )
                              }
                          }
                          // 点左胶囊 = 展开回两行（不导航）。覆盖层在导航栏之后组合 →
                          // 命中测试优先，收窄态的压缩 tab 不再接收点按。
                          Box(
                              Modifier
                                  .fillMaxWidth()
                                  .layout { measurable, constraints ->
                                      val geom = compactGeom(constraints)
                                      val placeable = measurable.measure(
                                          Constraints(
                                              minWidth = geom.capsuleWidth.roundToInt().coerceAtLeast(1),
                                              maxWidth = geom.capsuleWidth.roundToInt().coerceAtLeast(1),
                                              minHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                              maxHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                          ),
                                      )
                                      layout(constraints.maxWidth, navFullHeight().roundToInt()) {
                                          placeable.place(0, geom.top.roundToInt())
                                      }
                                  }
                                  .pointerInput(Unit) {
                                      detectTapGestures { barCollapse.expand() }
                                  },
                          )
                          // 右端脱离账户控件：宽度从 tab 格收成方形（带胶囊的回弹行程），
                          // searchAlpha 窗口更晚淡入。自带同材质玻璃面板（单格复用），
                          // 当前页=账户页时高亮。
                          Box(
                              Modifier
                                  .fillMaxWidth()
                                  .layout { measurable, constraints ->
                                      val geom = compactGeom(constraints)
                                      val placeable = measurable.measure(
                                          Constraints(
                                              minWidth = geom.searchWidth.roundToInt().coerceAtLeast(1),
                                              maxWidth = geom.searchWidth.roundToInt().coerceAtLeast(1),
                                              minHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                              maxHeight = geom.controlHeight.roundToInt().coerceAtLeast(1),
                                          ),
                                      )
                                      layout(constraints.maxWidth, navFullHeight().roundToInt()) {
                                          placeable.place(
                                              (constraints.maxWidth - geom.searchWidth).roundToInt(),
                                              geom.top.roundToInt(),
                                          )
                                      }
                                  }
                                  .graphicsLayer {
                                      alpha = BarCollapsePolicy.searchAlpha(barCollapse.progress)
                                  }
                                  .pointerInput(Unit) {
                                      // 点账户控件 = 展开回两行 + 跳账户页
                                      detectTapGestures {
                                          barCollapse.expand()
                                          onSelectTab(detachedIndex)
                                      }
                                  },
                          ) {
                              if (navLiquid) {
                                  LiquidNavigationBar(
                                      // 收窄态只显示图标不显示文字（AM++ 口径）：去 label
                                      items = listOf(
                                          navDestinations[detachedIndex.coerceAtLeast(0)]
                                              .copy(label = null),
                                      ),
                                      selectedIndex = 0,
                                      // 点账户 = 展开回两行 + 跳账户页（挂 onSelect，
                                      // 内部 clickable 消费点击 —— 外层 tap 层收不到）
                                      onSelect = {
                                          barCollapse.expand()
                                          onSelectTab(detachedIndex)
                                      },
                                      backdrop = liquidBackdrop,
                                      height = with(density) { BarCollapsePolicy.CONTROL_DP.dp },
                                      // 高亮口径：当前页=账户页 → accent glyph；否则中性
                                      selectedColors = listOf(
                                          if (tab == detachedTab) {
                                              tabAccentColor(detachedTab, darkTheme)
                                          } else {
                                              neutralTint
                                          },
                                      ),
                                      // 收窄态不显示导航轨浮标（AM++ 口径）
                                      showIndicator = false,
                                      // 单格恒回调（同上，否则点击失效）
                                      alwaysFireOnSelect = true,
                                  )
                              } else {
                                  // miuix 玻璃：glassPanel 自绘玻璃方 + 账户 glyph
                                  //（官方 GlassNavigationBar 的指示泡关不掉 —— 外部库）
                                  CompactGlassCell(
                                      icon = navDestinations[detachedIndex.coerceAtLeast(0)].icon,
                                      tint =
                                          if (tab == detachedTab) tabAccentColor(detachedTab, darkTheme)
                                          else neutralTint,
                                      // 点账户 = 展开回两行 + 跳账户页（挂自绘 clickable）
                                      onClick = {
                                          barCollapse.expand()
                                          onSelectTab(detachedIndex)
                                      },
                                  )
                              }
                          }
                      }
                      }
                  }
                  }
              } else if (sub.showsNowPlayingBar()) {
                  // 畅听系子页面（歌单 / Agent 歌单 / 收藏 / 下载）没有底部导航栏：
                  // 播放条直接坐在底栏位置 —— 左右 24dp 与悬浮底栏同宽，向下只让出
                  // 系统导航栏 + 8dp 呼吸（与「播放条 + 导航栏」那套的间距一致）。
                  // 没在播就整块不组合，页面底部留白靠 LocalNowPlayingBarInset 现算。
                  val playerState = rememberPlayerBarSnapshot()
                  if (playerState.track != null) {
                      Column(
                          modifier = Modifier
                              .fillMaxWidth()
                              .padding(
                                  start = 24.dp,
                                  end = 24.dp,
                                  bottom = systemNavBarsHeight + 8.dp,
                              ),
                      ) {
                          if (navLiquid) {
                              LiquidNowPlayingBar(
                                  state = playerState,
                                  backdrop = liquidBackdrop,
                                  // 点按 = 线性匀速展开 sheet（模拟拖拽的恒速手感，
                                  // 与上拖进入对齐）；详情页「播放乐曲」仍走路由进播放页
                                  onOpenPlayer = { barCollapse.expand(); playerSheet.openLinear() },
                                  // 上拖 = 跟手展开 sheet
                                  onExpandDrag = { barCollapse.expand(); playerSheet.dragBy(it) },
                                  onExpandSettle = { playerSheet.settle(it) },
                                  // 收窄态封面随行压矮略微缩小（AM++ 视觉，draw 相位零重组）
                                  coverScale = {
                                      androidx.compose.ui.util.lerp(
                                          1f, 0.82f,
                                          BarCollapsePolicy.progress(barCollapse.miniVertical),
                                      )
                                  },
                                  // 实测迷你条顶沿在根坐标中的 Y = sheet 面板行程
                                  //（迷你条顶沿 → 屏幕顶沿）。sheet 激活期间条正被
                                  // 下沉位移，冻结测量避免反馈。
                                  modifier = Modifier.onGloballyPositioned {
                                      if (!playerSheet.dragging &&
                                          playerSheet.progress.value <= 0.0001f &&
                                          barCollapse.progress < 0.01f
                                      ) {
                                          playerSheet.travelPx = it.positionInRoot().y
                                          if (it.size.height > 0) {
                                              playerSheet.barHeightPx = it.size.height.toFloat()
                                          }
                                          if (it.size.width > 0) {
                                              playerSheet.barWidthPx = it.size.width.toFloat()
                                          }
                                      }
                                  },
                              )
                          } else {
                              NowPlayingBar(
                                  state = playerState,
                                  backdrop = glassNavBackdrop,
                                  // 点按 = 线性匀速展开 sheet（模拟拖拽的恒速手感，
                                  // 与上拖进入对齐）；详情页「播放乐曲」仍走路由进播放页
                                  onOpenPlayer = { barCollapse.expand(); playerSheet.openLinear() },
                                  // 上拖 = 跟手展开 sheet
                                  onExpandDrag = { barCollapse.expand(); playerSheet.dragBy(it) },
                                  onExpandSettle = { playerSheet.settle(it) },
                                  // 收窄态封面随行压矮略微缩小（AM++ 视觉，draw 相位零重组）
                                  coverScale = {
                                      androidx.compose.ui.util.lerp(
                                          1f, 0.82f,
                                          BarCollapsePolicy.progress(barCollapse.miniVertical),
                                      )
                                  },
                                  // 实测迷你条顶沿在根坐标中的 Y = sheet 面板行程
                                  modifier = Modifier.onGloballyPositioned {
                                      if (!playerSheet.dragging &&
                                          playerSheet.progress.value <= 0.0001f &&
                                          barCollapse.progress < 0.01f
                                      ) {
                                          playerSheet.travelPx = it.positionInRoot().y
                                          if (it.size.height > 0) {
                                              playerSheet.barHeightPx = it.size.height.toFloat()
                                          }
                                          if (it.size.width > 0) {
                                              playerSheet.barWidthPx = it.size.width.toFloat()
                                          }
                                      }
                                  },
                              )
                          }
                      }
                  }
              }
              }
    }

    var predictiveBackTarget by remember { mutableStateOf<Any?>(null) }
    PredictiveBackHandler(enabled = subStack.isNotEmpty()) { events ->
        try {
            // 极快连击兜底：上一次飞出还没走完就起了新手势——收掉旧飞出并复位，
            // 页面回到缩小态交由新手势接管（旧预览层随新 target 重挂，状态回存）
            flyOutJob?.cancel()
            flyOutProgress.snapTo(0f)
            suppressPageTransition = false
            predictiveBackTarget = subStack.dropLast(1).lastOrNull() ?: selectedTab
            events.collect { event ->
                predictiveBackEdge = event.swipeEdge
                predictiveBackProgress.snapTo(event.progress)
            }
            // ── 提交：连贯返回动画 ──
            // 手势松手时页面停在缩小态、下层预览已露出。这里**不归零、不重启**
            // AnimatedContent：flyOutProgress 从当前形态接力飞出（沿手势方向加速
            // 滑出屏幕 + 末端淡出），飞出完成后做无感交接——先卸预览层（真实
            // holder 的 saved state 随 onForgotten 回存），下一帧 popPage（snap
            // 转场），正式页按原 key 恢复状态，与预览逐像素同源。
            flyOutJob = frameScope.launch {
                flyOutProgress.animateTo(
                    1f,
                    tween(KibaMotion.millis(240), easing = ExpandAccelerateEasing),
                )
                predictiveBackTarget = null
                withFrameNanos { }
                suppressPageTransition = true
                popPage()
                predictiveBackProgress.snapTo(0f)
                flyOutProgress.snapTo(0f)
                // snap 窗口保持两帧，让 AnimatedContent 以瞬时切换完成本次返回
                withFrameNanos { }
                withFrameNanos { }
                suppressPageTransition = false
            }
        } catch (e: CancellationException) {
            // 弹回动画要活过本协程的取消，交给界面作用域跑
            frameScope.launch {
                predictiveBackProgress.animateTo(
                    0f,
                    spring(stiffness = Spring.StiffnessMediumLow),
                )
                predictiveBackTarget = null
            }
            throw e
        }
    }

    // 最顶层页面（无子页栈）二次返回确认退出：第一次提示「再次返回将返回到桌面」
    // 并弹回展开，2 秒内第二次返回则整页沿手势方向飞出后 finish 回桌面（与子页
    // 返回同一套飞出段）。与上面的子页返回 handler 互斥（enabled 条件互补）。
    var lastBackToExitAt by remember { mutableLongStateOf(0L) }
    PredictiveBackHandler(enabled = subStack.isEmpty()) { events ->
        try {
            events.collect { event ->
                predictiveBackEdge = event.swipeEdge
                predictiveBackProgress.snapTo(event.progress)
            }
            val now = System.currentTimeMillis()
            if (now - lastBackToExitAt < 2000L) {
                frameScope.launch {
                    flyOutProgress.animateTo(
                        1f,
                        tween(KibaMotion.millis(200), easing = ExpandAccelerateEasing),
                    )
                    context.findHostActivity()?.finish()
                }
            } else {
                lastBackToExitAt = now
                Toast.makeText(context, "再次返回将返回到桌面", Toast.LENGTH_SHORT).show()
                // 第一次确认：页面弹回展开（不是瞬切归位）
                frameScope.launch {
                    predictiveBackProgress.animateTo(
                        0f,
                        spring(stiffness = Spring.StiffnessMediumLow),
                    )
                }
            }
        } catch (e: CancellationException) {
            // 弹回动画要活过本协程的取消，交给界面作用域跑
            frameScope.launch {
                predictiveBackProgress.animateTo(
                    0f,
                    spring(stiffness = Spring.StiffnessMediumLow),
                )
            }
            throw e
        }
    }

    CompositionLocalProvider(
        LocalGlassDialogBackdrop provides glassNavBackdrop,
        // 液态玻璃弹层用同一条内容取景层的 kyant 版本；SOFT 时置 null，弹层回落 miuix glass
        // 混搭：任一区域为液态就提供液态取景（液态控件自己按区域闸门决定是否用它）
        LocalLiquidBackdrop provides if (anyLiquid) liquidBackdrop else null,
    ) {
      // 预测性返回下层预览：z 序在 Scaffold（缩小层）之下，手势中随缩小露出。
      // 预览层是目标页的**完整镜像**（独立 Scaffold：顶栏 + 内容 + 底栏），并复用
      // 真实 pageStateHolder——预览与提交后正式页恢复的状态完全同源，交接无缝。
      // ⚠️ 不变式：预览层组合即消费真实 holder 的 saved state，popPage 必须在
      // 预览层卸载后的下一帧执行（见返回 handler 交接时序）；取消路径安全。
      // 预览层不注册取景层（layerBackdrop），玻璃顶栏传 null——否则玻璃采样会把
      // 上层页面内容折射进预览顶栏；外层 Box 底色铺 miuix surface（页面底色守则）。
      Box(modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
          predictiveBackTarget?.let { preview ->
              val previewSeed = remember(preview) { topBarMemory[pageKey(preview)] ?: (0f to 0f) }
              val previewTopAppBarState = rememberTopAppBarState()
              LaunchedEffect(preview) {
                  previewTopAppBarState.heightOffset = previewSeed.first
                  previewTopAppBarState.contentOffset = previewSeed.second
              }
              val previewScrollBehavior = MiuixScrollBehavior(previewTopAppBarState)
              Scaffold(
                  modifier = Modifier.fillMaxSize(),
                  contentWindowInsets = WindowInsets(0, 0, 0, 0),
                  topBar = {
                      pageTopBar(preview, previewScrollBehavior, previewTopAppBarState, false, null, false)
                  },
                  bottomBar = {
                      pageBottomBar(preview as? KibaTab ?: selectedTab, preview as? KibaSubPage)
                  },
              ) { previewPadding ->
                  val previewClearance = previewPadding.calculateTopPadding()
                  val previewNowPlayingInset = if (preview is KibaSubPage) {
                      (previewPadding.calculateBottomPadding() - systemNavBarsHeight).coerceAtLeast(0.dp)
                  } else {
                      0.dp
                  }
                  CompositionLocalProvider(
                      LocalTopBarClearance provides previewClearance,
                      LocalNavBarBottomPadding provides navBarBottomPadding,
                      LocalSystemNavBarBottom provides systemNavBarsHeight,
                      LocalNowPlayingBarInset provides previewNowPlayingInset,
                      // 预测性返回的下层预览不是真栈顶：预览里的封面顶栏不得写状态栏
                      LocalPageIsTop provides { false },
                  ) {
                      Box(modifier = Modifier.fillMaxSize()) {
                          pageStateHolder.SaveableStateProvider(pageKey(preview)) {
                              renderPage(preview, true)
                          }
                      }
                  }
              }
          }
      // ↓ Scaffold（缩小层）
      Scaffold(
          modifier = Modifier
              .fillMaxSize()
              // 预测性返回手势：进度驱动整页（顶栏 + 内容 + 底栏）缩小 / 朝手势侧贴边 /
              // 圆角出现，近似系统预测性返回的形态。进度 = 0 时不改写任何变换，
              // 平时零绘制开销；读的都是 state（Animatable value / edge），手势中逐帧重绘。
              .graphicsLayer {
                  val p = predictiveBackProgress.value
                  val f = flyOutProgress.value
                  if (p > 0f || f > 0f) {
                      val eased = p * p
                      val dir = if (predictiveBackEdge == BackEventCompat.EDGE_RIGHT) 1f else -1f
                      scaleX = lerp(1f, 0.92f, eased)
                      scaleY = lerp(1f, 0.92f, eased)
                      translationX = dir * eased * size.width * 0.02f
                      shape = RoundedCornerShape(lerp(0.dp, 32.dp, eased))
                      clip = true
                      if (f > 0f) {
                          // 提交飞出段：沿手势方向加速滑出屏幕 + 末端淡出，
                          // 与手势段连续（手势停在松手进度，飞出从这里接力走完）
                          val fe = f * f
                          translationX += dir * fe * size.width * 1.04f
                          val flyScale = lerp(1f, 0.9f, f)
                          scaleX *= flyScale
                          scaleY *= flyScale
                          alpha = 1f - f
                      }
                  }
              },
          // 关键：禁用默认 contentWindowInsets，让内容满高铺开
          contentWindowInsets = WindowInsets(0, 0, 0, 0),
          topBar = {
              // 顶栏玻璃模糊仅在「真·高级材质」开启时生效；关闭时提供 null，
              // GlassTopAppBar 自动回落为传统纯色默认样式（无模糊、无玻璃描边）。
              // 关于页不再豁免（与其他页面同一套顶栏材质）。谱面预览页不在这里给顶栏——
              // 它自带 miuix 普通 SmallTopAppBar（页内实色 + 自吃 padding），外层不叠。
              // 顶栏转场（自然下沉）：**仅**曲目详情/播放页（含中二详情）进出时
              // 新顶栏从屏幕上方滑落 + 淡入，旧顶栏向上滑出——其余转场（切 Tab、
              // 普通子页）保持淡切，避免下沉动画蔓延到所有顶栏（用户实证反馈）。
              // SizeTransform(clip=false) 让不同高度的顶栏（大标题 ↔
              // 播放页封面栏）高度平滑过渡，Scaffold padding 随动不留空带。
              AnimatedContent(
                  targetState = subStack.lastOrNull() ?: selectedTab,
                  transitionSpec = {
                      val sinkPage: (Any?) -> Boolean = {
                          it is KibaSubPage.SongPlayer ||
                              it is KibaSubPage.SongDetail ||
                              it is KibaSubPage.ChuniSongDetail
                      }
                      val initialTab = initialState as? KibaTab
                      val targetTab = targetState as? KibaTab
                      // 曲目卡片展开/收缩转场：顶栏动画置为瞬时切换，避免与
                      // 详情页自身的几何动画叠加变难看（播放页上拉不在此列，
                      // 顶栏下沉是既有设计）
                      val cardExpandTransition =
                          KibaMotion.advancedAnimationsEnabled &&
                              expandSourceRect != null &&
                              ((navForward &&
                                  (targetState is KibaSubPage.SongDetail ||
                                      targetState is KibaSubPage.ChuniSongDetail)) ||
                                  (!navForward &&
                                      (initialState is KibaSubPage.SongDetail ||
                                          initialState is KibaSubPage.ChuniSongDetail) &&
                                      targetState is KibaTab))
                      when {
                          // 预测性返回交接窗口：预览层已带完整顶栏，正式页顶栏瞬时切换
                          suppressPageTransition ->
                              fadeIn(snap()).togetherWith(fadeOut(snap()))
                                  .using(SizeTransform(clip = false))
                          // 卡片展开/收缩：顶栏瞬时切换，不参与几何动画
                          cardExpandTransition ->
                              fadeIn(tween(1)).togetherWith(fadeOut(tween(1)))
                          // 大封面顶栏页（歌曲 / 中二详情）进出：顶栏高度差异巨大
                          // （大封面 ≈ 状态栏 + 屏宽），SizeTransform 高度插值期间
                          // 退场 / 入场顶栏交叉淡化 + 内容区逐帧重排，表现为整页
                          // 夸张刷新（非动画观感，子页↔子页返回尤其明显）。顶栏瞬切，
                          // 内容区转场照常（位移 / 淡切保留）。
                          initialState is KibaSubPage.SongDetail ||
                              initialState is KibaSubPage.ChuniSongDetail ||
                              targetState is KibaSubPage.SongDetail ||
                              targetState is KibaSubPage.ChuniSongDetail ->
                              fadeIn(tween(1)).togetherWith(fadeOut(tween(1)))
                          // 收窄态出发：直接切换不做下沉（大标题从收窄态强行展开会残影跳变）
                          topBarWasCollapsed ->
                              fadeIn(tween(1)).togetherWith(fadeOut(tween(1)))
                          // 转场时长走 KibaMotion：设备评分 < 15 分时归零 = 直接切换
                          sinkPage(initialState) || sinkPage(targetState) ->
                              (slideInVertically(tween(KibaMotion.millis(260))) { -it } +
                                  fadeIn(tween(KibaMotion.millis(220))))
                                  .togetherWith(
                                      slideOutVertically(tween(KibaMotion.millis(200))) { -it / 2 } +
                                          fadeOut(tween(KibaMotion.millis(160)))
                                  )
                                  .using(SizeTransform(clip = false))
                          // 账户页专属的横向推屏已删除：它是过去「账户页顶栏更高、纯淡切会抖」
                          // 时补的，现在账户页换成大封面顶栏，与普通顶栏之间靠 AnimatedContent
                          // 自身的淡切 + SizeTransform 高度插值就够了。所有 Tab 统一走这一条，
                          // clip=false 保证大封面在高度收缩过程中不被裁掉。
                          else -> fadeIn(tween(KibaMotion.millis(200)))
                              .togetherWith(fadeOut(tween(KibaMotion.millis(140))))
                              .using(SizeTransform(clip = false))
                      }
                  },
                  label = "kiba-topbar",
              ) { topPage ->
                  pageTopBar(
                      topPage, scrollBehavior, topAppBarState, gameSwitchInteractive, glassNavBackdrop,
                      // 仅曲目页且搜索展开时隐藏整条顶栏（含按钮）与底栏；其它页/态不受影响。
                      songsSearchActive && topPage == KibaTab.Songs,
                  )
              }

              // 宿主级对话框（须在 Scaffold content 内渲染：弹层依赖的
              // PopupHost / 取景层 CompositionLocal 在这个作用域才就绪；
              // 放 KibaMainScreen 顶层会静默不渲染）
              extHostDialog?.let { (dialogTitle, dialogMessage) ->
                  com.kira.kiba.ui.material.KibaGlassDialog(
                      show = true,
                      title = dialogTitle,
                      summary = dialogMessage,
                      onDismissRequest = { extHostDialog = null },
                  ) {
                      Row(modifier = Modifier.fillMaxWidth()) {
                          Spacer(Modifier.weight(1f))
                          top.yukonga.miuix.kmp.basic.TextButton(
                              text = "知道了",
                              onClick = { extHostDialog = null },
                          )
                      }
                  }
              }
          },
          bottomBar = {
              // 曲目页搜索覆盖层展开时，底栏（导航栏 + 迷你播放条）一并让位；
              // 搜索页全屏展示结果，避免底栏遮挡列表或误触切页。
              val bottomTopPage = subStack.lastOrNull() ?: selectedTab
              if (!(songsSearchActive && bottomTopPage == KibaTab.Songs)) {
                  pageBottomBar(selectedTab, subStack.lastOrNull() as? KibaSubPage)
              }
          }
      ) { padding ->
          // 顶栏遮挡量从 Scaffold 自身 padding 现取：顶栏塌缩时测量高度同步收缩，
          // 常量会留下一条不透带（Termux Ultra GlassPageHost 同款做法）。
          val topBarClearance = padding.calculateTopPadding()
          // 同步到函数级状态：renderPage 的 ExtPage 分支（预览层 / 转场层）需要
          topBarClearanceDp = topBarClearance
          // 底栏实际占高（含系统导航栏）。二级页里底栏槽只有「正在播放」条，
          // 减掉系统导航栏就是页面该额外让出的净高；无播放条时底栏高 0 → 自然为 0。
          // 主页 Tab 恒为 0：那些页走 withNavBar=true 的留白口径（导航栏 + 播放条分别计），
          // 这里再叠一份会翻倍。
          val nowPlayingInset = if (subStack.isEmpty()) {
              0.dp
          } else {
              (padding.calculateBottomPadding() - systemNavBarsHeight).coerceAtLeast(0.dp)
          }
          // 主页迷你播放条让位量：主页五 Tab 常驻播放条（正在播放即可）出现时统一
          // 垫高（胶囊 66dp + 间距），动画过渡与 Songs/Listen 的两阶段垫高同节拍。
          // 二级页恒 0（它们的播放条占高走 LocalNowPlayingBarInset）。
          //
          // 收窄联动：底栏收窄后迷你条下沉进导航行、不再额外占高，让位按收窄进度
          // 逐帧收缩回「正常底栏让位」（0）；反向展开时再逐帧涨回去。收窄进度是
          // 弹簧动画值，读它即每帧重组本 lambda，过渡与底栏几何同节拍、不跳空。
          // v4.2.10：这里曾直接 collect 完整 PlayerState，播放中 positionMs 每 500ms
          // 刷新会重组整块内容区（含下方 .layerBackdrop(glassNavBackdrop) 取景层宿主），
          // 让底栏两条玻璃每 500ms 重录一次 → 收窄态左键 / 展开态导航栏稳态微抖。
          // 本处只用到「是否有曲」这一个布尔，投影后 derivedStateOf 结构相等过滤，
          // 位置刷新不再触发重组（与 7d988a1 对 bottomBar 的修复同一手法，此前漏了这处）。
          val playbackForInsetSource = SongPlaybackController.state.collectAsState()
          val hasTrackForInset by remember(playbackForInsetSource) {
              derivedStateOf { playbackForInsetSource.value.track != null }
          }
          val playingInset by animateDpAsState(
            targetValue = if (subStack.isEmpty() && hasTrackForInset) {
                NOW_PLAYING_BAR_CLEARANCE + 12.dp
            } else 0.dp,
            animationSpec = KibaMotion.snapOr(spring()),
            label = "homeMiniInset",
          )
          // 收窄进度（含弹簧过冲 → 钳到 0..1，避免让位出现负值）。
          // 乘 (1 - 进度)：展开态给足迷你条那一段，收窄态归零回到「正常底栏让位」，
          // 与底栏几何共用同一条纵向弹簧 —— 逐帧变化，过渡自然不跳空。
          val homeBarCollapsed = BarCollapsePolicy.progress(barCollapse.miniVertical)
          val homeMiniInset = playingInset * (1f - homeBarCollapsed)
          CompositionLocalProvider(
              LocalTopBarClearance provides topBarClearance,
              LocalNavBarBottomPadding provides navBarBottomPadding,
              LocalSystemNavBarBottom provides systemNavBarsHeight,
              LocalNowPlayingBarInset provides nowPlayingInset,
              LocalHomeMiniPlayerInset provides homeMiniInset,
              LocalHomeBarCollapsedFraction provides homeBarCollapsed,
          ) {
              // 玻璃弹层宿主必须与内容取景层是**兄弟**（同一个 Box 的两个子节点）：
              // GlassPopup 系原地渲染并采样内容层，若宿主挂在被 layerBackdrop 录制的
              // 子树里就是「祖先取样」——把祖先 RenderNode 画进自己的子树，
              // RenderNode 成环，RenderThread 的 prepareTreeImpl 无限递归 → 原生 SIGSEGV
              // （4.0.9 长按歌曲卡片闪退即此）。故宿主放外层，内容层留内层。
              Box(modifier = Modifier.fillMaxSize()) {
                  CompositionLocalProvider(LocalKibaGlassPopupHost provides this) {
                      Box(
                          modifier = Modifier
                              .fillMaxSize()
                              // 底栏滚动收窄触发：累计滚动 dy，≥64dp 收窄 / ≤-64dp 展开。
                              // consumed + available 一起累计 —— 列表中部滚动给 consumed；
                              // 顶/底边界的剩余惯性（unconsumed）直接构成 intent，
                              // 与 AM++ 的「边界 fling」判定等效。只在主 tab 页且
                              // 播放页 sheet 未激活时响应（见 onPostScroll 内的闸门）。
                              .nestedScroll(barCollapseScroll)
                              // 内容注册到取景层：顶栏/底栏透过它折射页面内容
                              .layerBackdrop(glassNavBackdrop)
                              // 液态玻璃另注册一条 kyant 取景链（两套 Backdrop 类型不通用）。
                              // 任一区域为液态时挂载（液态控件采样需要），全柔光不做二次
                              // 录制，滚动开销与改动前一致。
                              .then(if (anyLiquid) Modifier.liquidLayerBackdrop(liquidBackdrop) else Modifier)
                      ) {
                  val sub = subStack.lastOrNull()
                  // 页面切换动画：
                  // - 主页五个 Tab 之间：非线性横向推屏（按 index 判定方向，左侧页向左滑出 +
                  //   淡出，右侧页从屏幕外飞入 + 淡入），与二级页的位移+淡切刻意区分；
                  // - 二级页面：从右滑入、返回时滑出。
                  AnimatedContent(
                      targetState = subStack.lastOrNull() ?: selectedTab,
                      transitionSpec = {
                      val initialTab = initialState as? KibaTab
                      val targetTab = targetState as? KibaTab
                      val isSub = targetState is KibaSubPage
                      val forward = navForward
                      // 高级转场闸门：评分 > 40 分才启用卡片展开 / 播放页上拉；
                      // 低分机（或无卡片来源矩形）全部回落到普通位移+淡切分支
                      val advancedAnim = KibaMotion.advancedAnimationsEnabled
                      // 展开：进曲目详情（舞萌/中二）且本次 push 来自歌曲卡片点击
                      val cardExpandIn = forward && advancedAnim &&
                          expandSourceRect != null &&
                          (targetState is KibaSubPage.SongDetail ||
                              targetState is KibaSubPage.ChuniSongDetail)
                      // 收缩：从曲目详情返回列表（目标回到 Tab 才收缩，子页↔子页保持淡切）
                      val cardShrinkOut = !forward && advancedAnim &&
                          expandSourceRect != null && targetTab != null &&
                          (initialState is KibaSubPage.SongDetail ||
                              initialState is KibaSubPage.ChuniSongDetail)
                      // 上拉：进音乐播放页（任何入口，无需来源矩形）
                      val playerPullUp = forward && advancedAnim &&
                          targetState is KibaSubPage.SongPlayer
                      // 下沉：从音乐播放页返回
                      val playerSinkOut = !forward && advancedAnim &&
                          initialState is KibaSubPage.SongPlayer
                      // 预测性返回交接窗口：预览层已完整呈现目标页，正式页瞬时切换，
                      // 不重启滑入/淡入动画（返回动画由缩小层的飞出段独立完成）
                      if (suppressPageTransition) {
                          fadeIn(snap()).togetherWith(fadeOut(snap()))
                      } else if (initialTab != null && targetTab != null) {
                              // +1 = 目标在右侧（页面向左推），-1 = 目标在左侧（页面向右推）
                              val direction = if (targetTab.ordinal > initialTab.ordinal) 1 else -1
                              (slideInHorizontally(
                                  animationSpec = tween(
                                      KibaMotion.millis(380),
                                      easing = TabSwitchEasing,
                                  ),
                                  initialOffsetX = { full -> full * direction },
                              ) + fadeIn(tween(KibaMotion.millis(220), delayMillis = 40)))
                                  .togetherWith(
                                      slideOutHorizontally(
                                          animationSpec = tween(
                                              KibaMotion.millis(340),
                                              easing = TabSwitchEasing,
                                          ),
                                          targetOffsetX = { full -> -full * direction },
                                      ) + fadeOut(tween(KibaMotion.millis(200))),
                                  )
                          } else if (cardExpandIn) {
                              // 卡片展开：详情页几何由 SongDetailExpandHost 的 Animatable 驱动；
                              // enter 用「零位移占位 slideIn」撑起 420ms 转场窗口让展开走完
                              slideInVertically(
                                  tween(KibaMotion.millis(420), easing = ExpandDecelerateEasing),
                              ) { 0 }
                                  .togetherWith(fadeOut(tween(KibaMotion.millis(240))))
                          } else if (cardShrinkOut) {
                              // 卡片收缩：下层列表页照常淡入+轻推；退场详情页用「微位移占位」
                              // slideOut 撑住转场时钟 —— 父转场一旦结束就会卸载退场内容，
                              // Animatable 驱动的收缩动画会被掐断。位移必须非零：
                              // 0→0 的动画会被瞬间判定完成（实测退场内容被立即卸载），
                              // 全屏的 1/200（≈14px）肉眼不可见但足以让时钟走满 400ms
                              (fadeIn(tween(KibaMotion.millis(200))) +
                                  slideInHorizontally(tween(KibaMotion.millis(240))) { it / 8 })
                                  .togetherWith(
                                      slideOutVertically(
                                          tween(KibaMotion.millis(400), easing = ExpandAccelerateEasing),
                                      ) { it / 200 }
                                  )
                          } else if (playerPullUp) {
                              // 播放页从屏幕底部非线性上拉盖到全屏，旧页原地保留被覆盖
                              slideInVertically(
                                  tween(KibaMotion.millis(420), easing = ExpandDecelerateEasing),
                              ) { it }
                                  .togetherWith(ExitTransition.None)
                          } else if (playerSinkOut) {
                              // 播放页向屏幕底部下沉退场，下层页面淡入+轻推补位
                              // （播放页压顶由内容分支的 zIndex 保证）
                              (fadeIn(tween(KibaMotion.millis(200))) +
                                  slideInHorizontally(tween(KibaMotion.millis(240))) { it / 8 })
                                  .togetherWith(
                                      slideOutVertically(
                                          tween(KibaMotion.millis(380), easing = ExpandAccelerateEasing),
                                      ) { it }
                                  )
                          } else if (isSub) {
                              if (forward) {
                                  (slideInHorizontally(tween(KibaMotion.millis(260))) { it / 4 } +
                                      fadeIn(tween(KibaMotion.millis(200))))
                                      .togetherWith(fadeOut(tween(KibaMotion.millis(160))))
                              } else {
                                  (fadeIn(tween(KibaMotion.millis(200))))
                                      .togetherWith(
                                          slideOutHorizontally(tween(KibaMotion.millis(240))) { it / 4 } +
                                              fadeOut(tween(KibaMotion.millis(200)))
                                      )
                              }
                          } else {
                              (fadeIn(tween(KibaMotion.millis(200))) +
                                  slideInHorizontally(tween(KibaMotion.millis(240))) { it / 8 })
                                  .togetherWith(fadeOut(tween(KibaMotion.millis(160))))
                          }
                      },
                      label = "kiba-page",
                  ) { target ->
                      // 按页面隔离保存状态：push 子页时当前页 state 存入 holder，
                      // 返回时恢复（滚动位置/输入内容不丢）；切 Tab 时已在 onSelect 清空目标页。
                      // 栈顶判定喂给 LocalPageIsTop（实时 lambda）：AnimatedContent 的 outgoing
                      // 内容在转场期间仍以旧 target 组合，但 lambda 每次调用都读当前 subStack，
                      // 旧页的封面顶栏 effect 一旦因共享 topAppBarState 变化在转场中重启，
                      // 就能读到「已失权」并放弃写状态栏——不再覆盖顶层兜底的主题默认色。
                      // （快照 Boolean 会被冻结在进入时的 true，正是返回后状态栏卡白字的根因。）
                      CompositionLocalProvider(
                          LocalPageIsTop provides { target == (subStack.lastOrNull() ?: selectedTab) },
                      ) {
                          pageStateHolder.SaveableStateProvider(pageKey(target)) {
                              renderPage(target, false)
                          }
                      }
                  }

                  // 后台谱面播放的控制入口在系统媒体通知（ChartPlaybackService），
                  // 应用内不再挂常驻控制条。
                  }
                      } // 内层：内容取景层 Box
                  } // 外层：玻璃弹层宿主 Box
          }
      }
      // 播放页 sheet：盖在 Scaffold（含顶栏/底栏）之上，迷你条上拖跟手展开。
      // 组合顺序在 Scaffold 之后（最末）→ 其内部预测性返回 handler 优先级最高。
      // backdrop = 主 Scaffold 的玻璃取景层，卡片拖拽期呈现柔光玻璃观感；
      // 液态玻璃档 miuix 取景链已摘除，传 null 回落黑底座（展开后本即黑底，观感一致）。
      PlayerSheetOverlay(
          state = playerSheet,
          systemNavBarsHeight = systemNavBarsHeight,
          // 混搭口径：sheet 承接层（迷你条内容镜像 + 卡片展开质感）跟「导航栏」材质
          miniLiquid = navLiquid,
          // 顶栏液态按钮 / 皮肤取景层：任一区域液态就要注册（混搭时仅按钮区液态也需）
          sheetAnyLiquid = anyLiquid,
          modifier = Modifier.fillMaxSize(),
          // 卡片展开期的玻璃质感采样主屏取景层（透过卡片看到底层曲库页）。柔光档
          // 走 miuix glassPanel(glassNavBackdrop)，液态档走 kyant drawBackdrop(liquidBackdrop)，
          // 拉伸时呈现对应材质的模糊/折射，而不是纯白。两条取景层都注册在 Scaffold
          // 内容层、与本 sheet 是兄弟节点，不成环。
          backdrop = glassNavBackdrop,
          liquidCardBackdrop = if (navLiquid) liquidBackdrop else null,
          // 4.3.13 sheet 展开期卡片随曲库国服主题染色（与迷你条无缝衔接）。口径与
          // pageBottomBar 的 LocalActive 一致：仅曲目主列表页且主题开；落位后玻璃层
          // 撤掉自动恢复播放页原样。sheet 在 Scaffold 之后，读不到 LocalActive，显式传。
          songThemed = selectedTab == KibaTab.Songs && subStack.isEmpty() && songThemeEnabledHere,
      )
    }
      } // 预测性返回预览层 Box
}

/** 从 Composable 拿到的 Context 链向上找到宿主 Activity（二次返回退出用）。 */
private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * 构造底部导航栏的 Kiba 产品 Logo（栅格 [BitmapPainter]）。
 *
 * 直接拿 adaptive-icon 的 foreground 会「又小又细」：该图四周有安全区留白
 * （实测 432×432 里图案仅占 ~60% 画布），且是细线稿。这里做三件事：
 *  1) 扫描非透明像素包围盒并裁掉透明留白，等比铺满画布 → 视觉尺寸与其它图标一致；
 *  2) 以 9 个轻微偏移重复叠画（等效形态学膨胀 ≈1px）→ 线条增粗，对齐线性图标笔重；
 *  3) 整体染色（亮色→黑 / 暗色→白），保留原 alpha 抗锯齿。
 *
 * 任何机型/资源异常都返回 null，调用方回退到占位矢量图标，绝不因底部导航拖垮启动。
 */
private fun buildTintedNavLogo(context: android.content.Context, dark: Boolean): BitmapPainter? {
    return runCatching {
        val src = ContextCompat.getDrawable(context, R.drawable.ic_logo_lineart)
            ?.toBitmap() ?: return@runCatching null
        val bmp = if (src.config == android.graphics.Bitmap.Config.ARGB_8888) src
        else src.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return@runCatching null

        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        // 1) 非透明像素包围盒（alpha > 24 视为有效内容）
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (((px[row + x] ushr 24) and 0xFF) > 24) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return@runCatching null
        val cw = maxX - minX + 1
        val ch = maxY - minY + 1
        val cropped = android.graphics.Bitmap.createBitmap(bmp, minX, minY, cw, ch)

        // 2) 超采样到 128px 正方形画布；铺满 86%（叠加膨胀后 ≈ 28dp 槽位的正常字形大小）
        val size = 128
        val out = android.graphics.Bitmap.createBitmap(
            size, size, android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(out)
        val inner = size * 0.86f
        val scale = inner / maxOf(cw, ch)
        val dw = cw * scale
        val dh = ch * scale
        val left = (size - dw) / 2f
        val top = (size - dh) / 2f

        // 3) 染色 + 膨胀：9 向轻微偏移叠画，线条变粗且边缘自然抗锯齿
        val tint = if (dark) android.graphics.Color.WHITE else android.graphics.Color.BLACK
        val paint = android.graphics.Paint(
            android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
        )
        paint.colorFilter = android.graphics.PorterDuffColorFilter(
            tint, android.graphics.PorterDuff.Mode.SRC_IN
        )
        val r = 1.3f
        val offs = floatArrayOf(
            0f, 0f, r, 0f, -r, 0f, 0f, r, 0f, -r, r, r, -r, -r, r, -r, -r, r
        )
        val dst = android.graphics.RectF()
        var i = 0
        while (i < offs.size) {
            val dx = offs[i]
            val dy = offs[i + 1]
            dst.set(left + dx, top + dy, left + dw + dx, top + dh + dy)
            canvas.drawBitmap(cropped, null, dst, paint)
            i += 2
        }
        BitmapPainter(out.asImageBitmap())
    }.getOrNull()
}
