package com.kira.kiba.ui.songs

import androidx.compose.ui.geometry.Rect
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.asFlow
import com.kira.kiba.ui.common.KibaButton
import com.kira.kiba.ui.material.LocalAdvancedMaterialEnabled
import com.kira.kiba.ui.material.SongTheme
import com.kira.kiba.ui.material.LocalTopBarDialogMaterial
import com.kira.kiba.ui.material.MaterialFamily
import com.kira.kiba.ui.material.standardTopBarSkin
import com.kira.kiba.ui.material.liquid.LocalLiquidBackdrop
import com.kira.kiba.ui.material.liquid.LiquidTopBarSkin
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import com.kira.kiba.core.data.ChuniSongSync
import com.kira.kiba.core.data.DxRatingInfo
import com.kira.kiba.core.data.SongDataSync
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChartEntity
import com.kira.kiba.core.db.entity.ChuniSongWithCharts
import com.kira.kiba.core.db.entity.SongWithChartsEntity
import com.kira.kiba.core.model.ChuniDiffType
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.SongGroupMode
import com.kira.kiba.core.model.SongSortMode
import com.kira.kiba.core.model.sortedBySongMode
import com.kira.kiba.core.repository.ChuniSongWithChartRepository
import com.kira.kiba.core.repository.SongWithChartRepository
import com.kira.kiba.core.state.KibaState
import com.kira.kiba.core.state.SongRefreshSession
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.common.ChartTypeChip
import com.kira.kiba.ui.common.CoverFrame
import com.kira.kiba.ui.common.DifficultyChip
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.KibaSongRow
import com.kira.kiba.ui.common.difficultyShortLabel
import com.kira.kiba.ui.theme.KibaDimens
import com.kira.kiba.ui.theme.KibaType
import com.kira.kiba.ui.common.ListSnapshotCache
import com.kira.kiba.ui.common.collectAsStateCached
import com.kira.kiba.ui.common.copyTextToClipboard
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.difficultyLabel
import com.kira.kiba.ui.common.kibaIconTint
import com.kira.kiba.ui.common.kibaPressScale
import com.kira.kiba.core.playback.SongPlaybackController
import com.kira.kiba.ui.listen.toTrack
import com.kira.kiba.ui.songplayer.NOW_PLAYING_BAR_CLEARANCE
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.SongCardMenuHost
import com.kira.kiba.ui.common.rememberSongCardMenuState
import com.kira.kiba.ui.navigation.LocalHomeBarCollapsedFraction
import com.kira.kiba.ui.navigation.PageTransitionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import com.kira.kiba.ui.material.KibaGlassDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import androidx.compose.animation.core.spring
import com.kira.kiba.ui.theme.KibaMotion

/**
 * 曲目列表快照（进程级）：从歌曲详情返回时首帧即渲染上次的完整列表，
 * 否则 LazyColumn 空测量会把恢复出的滚动位置钳回 0（详见 [ListSnapshotCache]）。
 */
object SongsListCache : ListSnapshotCache<List<SongWithChartsEntity>>(emptyList())

/** 中二节奏曲目列表快照（进程级，同 [SongsListCache]）。 */
object ChuniSongsListCache : ListSnapshotCache<List<ChuniSongWithCharts>>(emptyList())

/*
 * 曲目页刷新进度卡的会话生命周期由 [SongRefreshSession] 的**任务计数**管理：
 * 谁发起刷新、发起几个任务，就登记几个待完成数，全部结束才收卡——不再依赖
 * 「舞萌与中二两边都进终态」，因为顶栏刷新在无更新时只跑舞萌一侧检查、中二侧永远
 * 停在 Idle，旧写法会让一张空卡片 + 一张「中二节奏曲库 等待同步…」长期挂在列表顶部。
 *
 * 只有曲目页的刷新入口（顶栏刷新按钮 / 更新对话框「立即更新」/ 空列表兜底按钮）传
 * `showProgress = true`；设置页的曲库更新选项不点亮。
 */

/**
 * 曲目页：真实曲库数据（SongWithChartRepository → Room → LiveData 响应式刷新）。
 *
 * 曲库更新链路（复刻 MaimaiData）：
 * - 启动 / 手动「检查更新」→ [SongDataSync.checkForUpdate] 拉 update.json 比对版本；
 * - 有新版本 → [SongDataSync.updateAvailable] 非空 → 弹出更新对话框（稍后 / 立即更新）；
 * - 立即更新 → [KibaState.refreshSongData] 下载 + 入库，Room LiveData 自动推送，列表即刷新；
 * - 顶部「曲库数据」卡常驻展示：当前版本 / 歌曲数 / 同步状态 / 下载进度。
 *
 * 搜索默认收起：点顶栏搜索按钮展开 GlassSearchOverlay。展开态由 [KibaMainScreen]
 * 持有（[searchActive]），以便搜索时把整条顶栏连同按钮和底栏一起隐藏；关闭 / 点结果进详情
 * 通过 [onSearchActiveChange] 回写 false，顶栏与底栏随之恢复。
 *
 * 游戏类型（[GameType]）：2.4.0 起切换开关移到**顶栏大标题行**（与大标题同频折叠），
 * 由 [KibaMainScreen] 持有状态并作为参数传入；切到中二节奏后列表立即换源
 * （舞萌 song_data / 中二节奏 chuni_song），持久化仍落 [SpUtil]。
 * 我页面 / 收藏 / 详情 / Best 也都按 SpUtil 里的当前游戏切换。
 *
 * @param searchActive 搜索覆盖层是否展开（受控于 KibaMainScreen）。
 * @param onSearchActiveChange 搜索展开态变化回调（关闭 / 点结果进详情时回写 false）。
 */
@Composable
fun SongsScreen(
    scrollBehavior: ScrollBehavior,
    searchActive: Boolean = false,
    onSearchActiveChange: (Boolean) -> Unit = {},
    // 当前游戏由顶栏大标题行的切换开关驱动（2.4.0 从列表首项迁到顶栏），
    // 页面只读这份状态，不再自己持有一份 rememberSaveable 副本。
    gameType: GameType = SpUtil.getGameType(),
    // 归类方式选择弹层：由顶栏归类按钮控制（曲目页不再放独立归类卡）
    showGroupPicker: Boolean = false,
    onDismissGroupPicker: () -> Unit = {},
    onSongClick: (SongWithChartsEntity) -> Unit = {},
    onChuniSongClick: (ChuniSongWithCharts) -> Unit = {},
    onOpenGroup: (mode: SongGroupMode, key: String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    // 主列表的查询串恒为空 → 始终展示全量曲库；真正的搜索在 GlassSearchOverlay 内
    // 用独立的 query 查询并渲染结果。保留这个 state 仅为兼容下方列表空态文案分支。
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    // 搜索结果列表的滚动状态：提到本层，供搜索栏底部材质带的显隐取用
    // （页面头 alpha=0、滑动后 alpha=1，与 GlassSearchOverlay 内置 band 同口径）。
    val searchListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // 换游戏后列表整体换源：回到顶部，避免停在上一个曲库的中段位置
    var lastGameType by remember { mutableStateOf(gameType) }
    LaunchedEffect(gameType) {
        if (lastGameType != gameType) {
            lastGameType = gameType
            listState.scrollToItem(0)
        }
    }

    val repo = remember {
        SongWithChartRepository.getInstance(AppDataBase.getInstance().songWithChartDao())
    }
    val chuniRepo = remember {
        ChuniSongWithChartRepository.getInstance(AppDataBase.getInstance().chuniSongWithChartDao())
    }
    // 超前曲显示位置（设置页切换）：作为 songsFlow 的重建键 + 分组排序参数，
    // 切换后 LiveData 重新收集、repository 重排生效，平铺/分组即时刷新。
    val advanceSongsFirst by SongWithChartRepository.advanceSongsFirst.collectAsState()
    // Room LiveData → Flow → Compose State（DB 更新后自动发射新列表）
    val songsFlow = remember(query, advanceSongsFirst) {
        repo.searchSongsWithCharts(
            searchText = query,
            genreList = emptyList(),
            versionList = emptyList(),
            selectLevel = null,
            sequencing = null,
            ds = null,
            isFavor = false,
            isMatchAlias = true,
            isMatchCharter = false,
            isMatchSongId = true,
        ).asFlow()
    }
    val songs by songsFlow.collectAsStateCached(SongsListCache)

    // 中二节奏列表（按搜索文本；收藏由收藏页单独承载，这里 isFavor=false）
    val chuniSongsFlow = remember(query) {
        chuniRepo.searchChuniSongsWithCharts(searchText = query, isFavor = false).asFlow()
    }
    val chuniSongs by chuniSongsFlow.collectAsStateCached(ChuniSongsListCache)

    // ── 排序（舞萌 / 中二节奏通用）──
    // 旧实现里顶栏 Sort 按钮只做「归类」，而归类被 gameType == MAIMAI 门控；
    // 中二节奏走 ChuniDao 写死的 ORDER BY id DESC，从头到尾没有任何排序环节，
    // 所以切到中二节奏后点排序选什么都毫无反应。这里两套曲库各自映射成
    // SongSortKey 后共用同一套比较器，排序对两个游戏同时生效。
    var sortMode by remember {
        mutableStateOf(SongSortMode.fromKey(SpUtil.getSongSortMode()))
    }
    // 排序走后台 + 进程级快照缓存：返回曲目页首帧直接复用上次结果，不卡主线程
    val sortedSongs = rememberPreparedSongs(
        source = songs,
        mode = sortMode,
        cache = MaimaiSortSnapshotCache,
        initial = songs,
    ) { list -> list.sortedBySongMode(sortMode, ::maimaiSongSortKey) }
    val sortedChuniSongs = rememberPreparedSongs(
        source = chuniSongs,
        mode = sortMode,
        cache = ChuniSortSnapshotCache,
        initial = chuniSongs,
    ) { list -> list.sortedBySongMode(sortMode, ::chuniSongSortKey) }

    // World's End 谱面（等级为汉字的特殊谱面，标题形如 [X]歌名）单独归类，不混入常规列表
    val chuniNormalSongs = remember(sortedChuniSongs) {
        sortedChuniSongs.filter { s -> s.charts.none { it.difficultyIndex == ChuniDiffType.WORLD_END.ordinal } }
    }
    val chuniWeSongs = remember(sortedChuniSongs) {
        sortedChuniSongs.filter { s -> s.charts.any { it.difficultyIndex == ChuniDiffType.WORLD_END.ordinal } }
    }

    // ── 归类：不归类（默认）/ 按版本 / 按等级 / 按 MASTER 谱师 / 按曲师 ──
    // 两个游戏都支持「按版本」和「按等级」；舞萌额外有「按谱师 / 曲师」（中二侧没有
    // 对应的产品口径，给了也是半成品，干脆不给）。搜索进行中强制平铺（搜索结果跨分组，
    // 归类入口暂隐），搜索清空后恢复。
    // 注意：groupMode 必须先于 grouping 声明（Kotlin 局部属性初始化顺序）。
    var groupMode by remember {
        mutableStateOf(SongGroupMode.fromKey(SpUtil.getSongGroupMode()))
    }
    // 当前游戏支持的归类方式：用户可能在舞萌侧选了「按谱师」，切到中二后
    // 这个偏好仍然存在，但必须降级成「不归类」而不是渲染一个空分组列表。
    val availableGroupModes = remember(gameType) {
        if (gameType == GameType.CHUNITHM) {
            listOf(SongGroupMode.NONE, SongGroupMode.VERSION, SongGroupMode.LEVEL)
        } else {
            SongGroupMode.entries.toList()
        }
    }
    val grouping = groupMode in availableGroupModes &&
        groupMode != SongGroupMode.NONE && query.isBlank()
    // gameType 必须进键：切游戏后 sortedSongs / groupMode / grouping 都可能
    // 原样不变（按版本归类对两游戏同时生效），缺了它分组会停留在上一个游戏的计算结果
    // ——舞萌切中二后 chuniGroups 还是「当时 gameType=MAIMAI 算出的空表」，列表一片空白。
    // 分组构建（全曲库 groupBy + 版本时间轴排序，上千首歌）走 Default 线程：
    // Room 列表落地时序不定，同步在组合里算会偶发把切页卡出可感知的顿挫。
    // 首帧短暂空分组可接受（数据本身也是异步到达的），计算完成后自动刷新。
    val groups by produceState<List<SongGroupEntry>>(emptyList(), sortedSongs, groupMode, grouping, gameType, advanceSongsFirst) {
        value = if (grouping && gameType == GameType.MAIMAI) {
            withContext(Dispatchers.Default) { buildSongGroups(sortedSongs, groupMode, advanceSongsFirst) }
        } else {
            emptyList()
        }
    }
    val chuniGroups by produceState<List<SongGroupEntry>>(emptyList(), sortedChuniSongs, groupMode, grouping, gameType) {
        value = if (grouping && gameType == GameType.CHUNITHM) {
            withContext(Dispatchers.Default) { buildChuniSongGroups(sortedChuniSongs, groupMode) }
        } else {
            emptyList()
        }
    }

    val syncState by SongDataSync.state.collectAsState()
    val chuniSyncState by ChuniSongSync.state.collectAsState()
    val updateAvailable by SongDataSync.updateAvailable.collectAsState()
    val localVersion = remember { SpUtil.getDataVersion() }
    val chuniLocalVersion = remember { ChuniSongSync.getLocalVersion() }
    val syncing = syncState is SongDataSync.SyncState.Checking ||
        syncState is SongDataSync.SyncState.Downloading
    val chuniSyncing = chuniSyncState is ChuniSongSync.SyncState.Syncing
    // 刷新进度卡：是否处于刷新会话中（见 [SongRefreshSession]）
    val refreshCardVisible by SongRefreshSession.visible.collectAsState()
    // 刷新收尾提示（成功 / 失败），可手动关闭：进度卡在终态不渲染，
    // 没有这张卡时「舞萌已是最新」这类秒完成的刷新用户完全感知不到。
    val refreshNotices by SongRefreshSession.notices.collectAsState()

    // 下拉刷新（miuix PullToRefresh）：isRefreshing 直接绑定刷新会话信号
    // [SongRefreshSession.visible] —— 正是驱动下方进度卡的那一份状态。于是下拉组件的
    // 「正在刷新…」文案与更新卡片同生共死：会话开始一起出现、会话结束一起收起，
    // 不引入第二份可能失步的本地布尔。顶栏刷新按钮已移除，这里是曲库页唯一手动入口。
    val pullToRefreshState = rememberPullToRefreshState()
    val triggerRefresh: () -> Unit = {
        // 按当前游戏分流（与旧顶栏刷新按钮一致）；同步中忽略重复下拉。
        if (gameType == GameType.CHUNITHM) {
            if (!chuniSyncing) KibaState.refreshChuniSongData(context, showProgress = true)
        } else if (!syncing) {
            // 有可用版本就直接下载入库，否则只检查更新。
            if (updateAvailable != null) {
                KibaState.refreshSongData(context, showProgress = true)
            } else {
                KibaState.checkSongUpdate(context, showProgress = true)
            }
        }
    }

    // 冷启动兜底：bootstrap 未跑（异常进程恢复等）时补一次检查
    // （后台检查不点亮进度卡，避免一进页面就闪一张「正在检查曲库更新」）
    LaunchedEffect(Unit) {
        if (SongDataSync.state.value is SongDataSync.SyncState.Idle) {
            KibaState.checkSongUpdate(context)
        }
    }

    // 每张进度卡只在自己的状态确实在跑（或刚失败）时渲染：
    // Done / Idle 一律不画——否则 Done 会渲染成一张空卡片、
    // 中二 Done 会渲染成「中二节奏曲库 等待同步…」，看着像卡死。
    val maimaiCardVisible = refreshCardVisible && syncState.isProgressCardState()
    val chuniCardVisible = refreshCardVisible && chuniSyncState.isProgressCardState()

    // 卡片出现时：列表立刻重置到顶 + 顶栏动画恢复展开。
    // 用 snapshotFlow 而非以 visible 为 key 的 LaunchedEffect：
    // 检查完成卡片消失会重启 effect 并打断滚动。列表用瞬移而非 animateScrollToItem——
    // 长列表（1300+ 首）的 spring 回顶又慢又易被打断；
    // 且歌曲 item 带 key，后插入的进度卡（key="sync_card"）会被锚定在视口外，
    // 必须等卡片进入组合（等一帧）后才能 scrollToItem(0)。
    LaunchedEffect(Unit) {
        snapshotFlow { refreshCardVisible }
            .filter { it }
            .collect {
                val topBarState = scrollBehavior.state
                topBarState.contentOffset = 0f
                launch {
                    if (topBarState.heightOffset < 0f) {
                        Animatable(topBarState.heightOffset).animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 300),
                        ) {
                            topBarState.heightOffset = value
                        }
                    }
                }
                withFrameNanos { }
                listState.scrollToItem(0)
            }
    }

    // 卡片插入 / 移除后的列表回顶（v4.2.26 修复「已是最新的提示卡顶进标题栏」，
    // v4.2.28 修复返回曲库页被常驻提示卡误触发置顶的回归）。
    //
    // 机制：列表 item 全带 key，LazyColumn 以 key 锚定首个可见项。置顶卡片
    // （进度卡 / 提示卡）插在锚点**上方**时，LazyColumn 为保住锚点的视觉位置，
    // 会把滚动偏移顶高一个卡高 —— 新卡因此落在视口上方、被顶栏盖住（顶栏画在
    // 内容上层，大标题直接压在卡上）；「进度卡 → 提示卡」换场再来一次反向漂移，
    // 提示卡就被顶进顶栏底下，且此后没有任何逻辑再纠正。
    //
    // 上面的 snapshotFlow 回顶为什么救不了：它跑在帧的 animation 阶段，
    // 早于该帧 composition 把新 item 插进列表 —— 时机撞不上换场帧。
    // 这里改以「卡片签名」为 key 重启 LaunchedEffect：effect 在组合应用**之后**才
    // 执行，此刻新 item 已在组合里，回顶必中；等下一帧布局落定，卡片恒在顶栏净空之下。
    //
    // v4.2.28 回归修复：refreshNotices 是进程级常驻的（用户不手动关就一直在），
    // 若直接以「当前可见」为条件，LaunchedEffect 在每次返回曲库页重新进入组合时
    // 必然首次执行，看到常驻 notice 就回顶，把 SaveableStateProvider 恢复出的滚动
    // 位置又清成 0 —— 表现为「返回自动置顶」。改为比对签名：只有卡片集合**真的变化**
    // （插入 / 移除 / 换场）时才回顶；首次进入与返回时签名未变都不动，正常浏览不受打扰。
    // 签名用 remember 保存，随曲库页组合一起被 SaveableStateProvider 跨 push/pop 恢复。
    val refreshSig = "$maimaiCardVisible|$chuniCardVisible|${refreshNotices.map { it.id }}"
    var lastRefreshSig by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(refreshSig) {
        val previous = lastRefreshSig
        lastRefreshSig = refreshSig
        if (previous != null && previous != refreshSig) {
            listState.scrollToItem(0)
        }
    }

    // 曲库数据更新提示（对齐 MaimaiData 的 MaterialDialog）
    if (updateAvailable != null) {
        SongDataUpdateDialog(
            localVersion = localVersion,
            remoteVersion = updateAvailable!!,
            onDismiss = { SongDataSync.dismissUpdatePrompt() },
            onConfirm = {
                SongDataSync.dismissUpdatePrompt()
                // 弹窗要立刻收起，updateAvailable 已被清空，必须显式要求下载否则只会重新检查
                KibaState.refreshAllSongData(
                    context,
                    forceMaimaiDownload = true,
                    showProgress = true,
                )
            },
        )
    }

    // 底部垫高两阶段：无播放底栏 = 悬浮导航栏一档；正在播放 = 再让出 NowPlayingBar
    // （66dp 胶囊 + 间距），否则列表尾部被底栏+导航栏双层遮挡。播放态切换时平滑过渡。
    // 底栏收窄后迷你条下沉进导航行，播放条那段让位按收窄进度收缩回「正常底栏让位」，
    // 与收窄弹簧同节拍逐帧过渡（不突变）。
    val barCollapsed = LocalHomeBarCollapsedFraction.current
    val bottomBarPlayerState by SongPlaybackController.state.collectAsState()
    val songsBottomExtra by animateDpAsState(
        targetValue = if (bottomBarPlayerState.track != null) {
            NOW_PLAYING_BAR_CLEARANCE + 16.dp
        } else 16.dp,
        animationSpec = KibaMotion.snapOr(spring()),
        label = "songsBottomExtra",
    )
    val songsEffectiveExtra = 16.dp + (songsBottomExtra - 16.dp) * (1f - barCollapsed)

    Box(Modifier.fillMaxSize()) {
        // 4.3.5 曲库国服主题：开关开 + 评分达标时铺 MaimaiData 同款动态背景。
        // 铺在 Scaffold 之下（z 序在前），列表卡片 / 顶栏 / 底栏照常叠在其上。
        if (SongTheme.LocalEnabled.current) {
            MaimaiDynamicBackground(Modifier.matchParentSize())
        }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color.Transparent,
    ) { padding ->
        // miuix 下拉刷新：包裹可滚动列表，接管 nestedScroll 并协调顶栏折叠。
        // isRefreshing 用刷新会话信号（见上），刷新文案走中文四态；
        // topPadding 让刷新头避开折叠顶栏——与列表 contentPadding 同一口径。
        PullToRefresh(
            isRefreshing = refreshCardVisible,
            onRefresh = triggerRefresh,
            pullToRefreshState = pullToRefreshState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(bottomExtra = songsEffectiveExtra),
            topAppBarScrollBehavior = scrollBehavior,
            color = MiuixTheme.colorScheme.primary,
            refreshTexts = listOf("下拉刷新曲库", "松开立即刷新", "正在刷新…", "刷新完成"),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = pageContentPadding(bottomExtra = songsEffectiveExtra),
            // 4.0：列表主体是卡片行，行间 8dp 缝隙；与顶栏/底栏的留白走 contentPadding。
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 刷新进度卡（置顶）：按各自状态独立渲染。
            // 曲目页刷新会**同时刷新舞萌与中二两边**，两张卡各展示一边的进度；
            // 只刷新一边（顶栏「无更新时」仅检查舞萌）时就只有一张卡。
            if (maimaiCardVisible) {
                item(key = "sync_card_maimai") {
                    SongsSyncProgressCard(state = syncState)
                }
            }
            if (chuniCardVisible) {
                item(key = "sync_card_chuni") {
                    ChuniSongsSyncProgressCard(state = chuniSyncState)
                }
            }

            // 刷新收尾提示（舞萌 / 中二各一张，右上角可关闭）。
            // 会话结束后进度卡立刻收走，靠这里把「已是最新 / 已更新 N 首」留给用户看。
            items(items = refreshNotices, key = { "refresh_notice_${it.id}" }) { notice ->
                RefreshNoticeCard(
                    notice = notice,
                    onDismiss = { SongRefreshSession.dismissNotice(notice.id) },
                )
            }

            // 搜索已移到 GlassSearchOverlay 全屏覆盖层（顶栏搜索按钮展开），
            // 主列表不再内嵌搜索栏——下方列表恒展示全量曲库。

            // 曲库数据卡与归类方式卡已移到顶栏按钮（刷新 / 归类），
            // 列表直接从搜索栏 / 分组入口 / 歌曲卡片开始。

            if (gameType == GameType.MAIMAI) {
                // ── 舞萌 ──
                if (songs.isEmpty()) {
                    item(key = "state") {
                        EmptyStateCard(
                            icon = MiuixIcons.Music,
                            text = when {
                                syncing -> "正在同步曲库"
                                query.isNotBlank() -> "没有匹配「$query」的曲目"
                                else -> "曲库为空。更新曲库后可浏览全部曲目"
                            },
                            action = if (syncing) {
                                null
                            } else {
                                {
                                    KibaButton(
                                        colors = ButtonDefaults.buttonColorsPrimary(),
                                        onClick = {
                                            // 空曲库必须真下载，不能退化成「只检查」
                                            KibaState.refreshAllSongData(
                                                context,
                                                forceMaimaiDownload = true,
                                                showProgress = true,
                                            )
                                        },
                                    ) {
                                        Text(text = "更新曲库")
                                    }
                                }
                            },
                        )
                    }
                }

                // 归类视图：分组入口（组名 + 歌曲数），点击进子页面
                if (grouping) {
                    items(items = groups, key = { it.key }) { group ->
                        SongGroupCard(
                            name = group.name,
                            count = group.count,
                            onClick = { onOpenGroup(groupMode, group.key) },
                        )
                    }
                } else {
                    if (sortedSongs.isNotEmpty()) {
                        item(key = "list_summary") {
                            ListSummaryRow(
                                count = sortedSongs.size,
                                trailing = sortMode.label.substringBefore("（"),
                            )
                        }
                    }
                    items(items = sortedSongs, key = { it.songData.id }) { song ->
                        SongCard(song = song, onClick = { onSongClick(song) })
                    }
                }
            } else {
                // ── 中二节奏（平铺时 World's End 单独归在列表尾部；归类时按版本混排）──
                if (chuniNormalSongs.isEmpty() && chuniWeSongs.isEmpty()) {
                    item(key = "chuni_state") {
                        EmptyStateCard(
                            icon = MiuixIcons.Music,
                            text = when {
                                chuniSyncing -> "正在同步中二节奏曲库"
                                query.isNotBlank() -> "没有匹配「$query」的中二曲目"
                                else -> "中二节奏曲库为空。同步后可浏览全部曲目"
                            },
                            action = if (chuniSyncing) {
                                null
                            } else {
                                {
                                    KibaButton(
                                        colors = ButtonDefaults.buttonColorsPrimary(),
                                        onClick = {
                                            KibaState.refreshAllSongData(context, showProgress = true)
                                        },
                                    ) {
                                        Text(text = "同步曲库")
                                    }
                                }
                            },
                        )
                    }
                } else if (grouping) {
                    // 归类视图：分组入口（版本名 / 等级 + 曲目数），点进子页看该组全部曲目
                    items(items = chuniGroups, key = { "chuni_group_${it.key}" }) { group ->
                        SongGroupCard(
                            name = group.name,
                            count = group.count,
                            onClick = { onOpenGroup(groupMode, group.key) },
                        )
                    }
                } else {
                    item(key = "list_summary") {
                        ListSummaryRow(
                            count = chuniNormalSongs.size + chuniWeSongs.size,
                            trailing = sortMode.label.substringBefore("（"),
                        )
                    }
                    items(items = chuniNormalSongs, key = { it.song.id }) { song ->
                        ChuniSongCard(song = song, onClick = { onChuniSongClick(song) })
                    }
                    if (chuniWeSongs.isNotEmpty()) {
                        item(key = "we_title") {
                            SectionTitle("World's End", trailing = "${chuniWeSongs.size} 首")
                        }
                        items(items = chuniWeSongs, key = { it.song.id }) { song ->
                            ChuniSongCard(song = song, onClick = { onChuniSongClick(song) })
                        }
                    }
                }
            }
        }
        }
    }

    // 搜索覆盖层（GlassSearchOverlay）：全屏玻璃搜索栏 + 结果列表。
    // content lambda 收到 query；空查询展示全量曲库，非空按歌名 / 别名 / ID 过滤
    // （沿用各自 repo 的搜索实现）。
    //
    // 搜索栏底部材质带：组件自带 band 由 scrollOffset 驱动——页面头（offset=0）不显示、
    // 滑动后淡入，正是需求要的显隐口径。SOFT / 材质关闭走组件自带 band（柔光渐进模糊 /
    // 纯色渐隐）；LIQUID 走项目液态皮肤——关掉组件 band 的模糊，自己叠一层 LiquidTopBarSkin
    // （固定搜索栏行高、无收窄态），用同一个 scrollOffset 派生显隐。
    // 混搭（MIX）时按「标题栏和对话框」区域材质（LocalTopBarDialogMaterial）决定走向。
    val bandFamily = LocalTopBarDialogMaterial.current
    val advancedMaterial = LocalAdvancedMaterialEnabled.current
    val liquidBand = advancedMaterial && bandFamily == MaterialFamily.LIQUID
    // 结果列表滚动偏移（px）：交给组件 band 与液态带共用，保证显隐同源。
    val searchScrollOffset: () -> Float = {
        when {
            searchListState.layoutInfo.totalItemsCount == 0 -> 0f
            searchListState.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
            else -> searchListState.firstVisibleItemScrollOffset.toFloat()
        }
    }
    // 液态带的显隐：与组件 bandProgress 同口径（offset > 0.5f 即视为已滚动）。
    val liquidBandVisible by remember {
        derivedStateOf { searchListState.firstVisibleItemIndex > 0 || searchListState.firstVisibleItemScrollOffset > 0 }
    }
    val liquidBandAlpha by animateFloatAsState(
        targetValue = if (searchActive && liquidBandVisible) 1f else 0f,
        animationSpec = KibaMotion.snapOr(spring()),
        label = "searchLiquidBandAlpha",
    )

    GlassSearchOverlay(
        expanded = searchActive,
        onDismissRequest = {
            onSearchActiveChange(false)
            query = ""
        },
        label = "搜索歌名 / 别名 / ID",
        searchIcon = MiuixIcons.Search,
        closeIcon = MiuixIcons.Close,
        // 标准 miuix 顶栏皮肤下全局渐进模糊降级为纯渐隐：搜索带也只留渐隐。
        blurEnabled = !liquidBand && !standardTopBarSkin(),
        scrollMaterialThreshold = GlassSearchOverlayDefaults.VerticalPadding + 12.dp,
        scrollOffset = searchScrollOffset,
    ) { searchText ->
        // 搜索覆盖层渲染在 SongsScreen 内、处于外层主内容区 liquidLayerBackdrop 的
        // **录制子树**里。液态带若直接采样 LocalLiquidBackdrop.current（祖先取景层），
        // 就是「祖先取样画进自己的子树」→ RenderNode 成环 → RenderThread 无限递归 →
        // 原生 SIGSEGV（液态主题才走此分支，故表现为液态下搜索闪退；同类坑见
        // KibaMainScreen 取景层宿主注释 / PlayerSheet 独立 backdrop）。
        // 修法同 PlayerSheet：建独立取景层录制结果列表，液态带作为**兄弟节点**采样它。
        val searchLiquidBackdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize()) {
            // 采样源：结果列表注册到独立取景层（挂在液态带的兄弟节点上，不成环）
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (liquidBand) Modifier.layerBackdrop(searchLiquidBackdrop) else Modifier),
            ) {
                SearchResultContent(
                    query = searchText,
                    gameType = gameType,
                    sortMode = sortMode,
                    listState = searchListState,
                    onSongClick = { song ->
                        onSearchActiveChange(false)
                        query = ""
                        onSongClick(song)
                    },
                    onChuniSongClick = { song ->
                        onSearchActiveChange(false)
                        query = ""
                        onChuniSongClick(song)
                    },
                )
            }
            // 液态材质带：垫在搜索栏与关闭按钮的最底部（含状态栏），固定行高无收窄态。
            // 置于 content 顶层→盖住列表滚上来的内容；搜索栏胶囊与按钮由组件在更上层绘制。
            // 采样独立层而非祖先层，兄弟取样不成环。
            if (liquidBand) {
                CompositionLocalProvider(LocalLiquidBackdrop provides searchLiquidBackdrop) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = liquidBandAlpha },
                    ) {
                        LiquidTopBarSkin(
                            backdrop = LocalLiquidBackdrop.current,
                            scrollBehavior = null,
                            collapsedHeight = GlassSearchOverlayDefaults.BarHeight +
                                GlassSearchOverlayDefaults.VerticalPadding * 2,
                        )
                    }
                }
            }
        }
    }
    }

    // 排序 / 归类选择弹层（单选圆点指示；由顶栏 Sort 按钮唤起）
    // 排序对舞萌和中二节奏同时生效；归类两个游戏都支持「按版本 / 按等级」。
    if (showGroupPicker) {
        KibaGlassDialog(
            show = true,
            title = "排序与归类",
            summary = "排序对两个游戏同时生效。按版本由新到旧、按等级由高到低排列；同一首歌的多个难度等级会分别进入对应分类。",
            onDismissRequest = onDismissGroupPicker,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "排序",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                SongSortMode.entries.forEach { mode ->
                    SongListOptionRow(
                        label = mode.label,
                        selected = sortMode == mode,
                        onClick = {
                            sortMode = mode
                            SpUtil.setSongSortMode(mode.key)
                            // 换排序后回到顶部，否则用户停留在旧列表的中段看不出变化
                            scope.launch { listState.scrollToItem(0) }
                            onDismissGroupPicker()
                        },
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (gameType == GameType.CHUNITHM) "归类 · 版本 / 等级" else "归类 · 版本 / 等级 / 谱师 / 曲师",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                availableGroupModes.forEach { mode ->
                    SongListOptionRow(
                        label = mode.label,
                        selected = groupMode == mode,
                        onClick = {
                            groupMode = mode
                            SpUtil.setSongGroupMode(mode.key)
                            scope.launch { listState.scrollToItem(0) }
                            onDismissGroupPicker()
                        },
                    )
                }
            }
        }
    }
}

/**
 * 归类分组入口卡（两个游戏共用）：版本名 / 谱师名 + 曲目数 + 右箭头。
 *
 * 4.0 起不再套 BasicComponent：分组名是主信息、曲目数降为行尾附注，
 * 右边一支细箭头提示「可进入」——比「标题 + 副标题两行」更省高度。
 */
@Composable
private fun SongGroupCard(
    name: String,
    count: Int,
    onClick: () -> Unit,
) {
    KibaPanel(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = KibaType.rowTitle,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$count 首",
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                MiuixIcons.ChevronForward,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * 列表概览行：左「共 N 首」、右「当前排序」。
 *
 * 排序状态原来只在弹层里可见，改完排序回到列表没有任何回执；这一行把它常驻在列表顶部，
 * 既是计数也是当前视图状态的说明。
 */
@Composable
private fun ListSummaryRow(count: Int, trailing: String) {
    // 4.3.9 曲库国服主题：概览行改白字（品红动态背景下 onSurface 近黑看不清）。
    // 内容区未 provide LocalActive，但本 composable 只在曲库列表出现，用全局开关即可。
    val captionColor = if (SongTheme.LocalEnabled.current) {
        Color.White
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$count 首",
            style = KibaType.caption,
            color = captionColor,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = trailing,
            style = KibaType.caption,
            color = captionColor.copy(alpha = 0.75f),
        )
    }
}

/** 排序 / 归类弹层里的单选项行（选中圆点 + 文案）。 */
@Composable
private fun SongListOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(
                    if (selected) MiuixTheme.colorScheme.primary else Color.Transparent
                )
                .border(
                    width = if (selected) 0.dp else 1.5.dp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    shape = CircleShape,
                ),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 曲库更新对话框（对应上游 MainActivity 的数据更新 MaterialDialog）。 */
@Composable
private fun SongDataUpdateDialog(
    localVersion: String,
    remoteVersion: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val summary = if (remoteVersion == SongDataSync.LXNS_ONLY_UPDATE) {
        "落雪国服曲库有更新（当前版本 $localVersion）"
    } else {
        "本地版本 $localVersion → 最新版本 $remoteVersion"
    }
    KibaGlassDialog(
        show = true,
        title = "曲库数据更新",
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "下载并导入最新曲库数据，歌曲列表会自动刷新。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "稍后", onClick = onDismiss)
                Spacer(Modifier.width(8.dp))
                TextButton(text = "立即更新", onClick = onConfirm)
            }
        }
    }
}

/**
 * 舞萌侧进度卡是否该出现：只有「进行中」与「刚失败」两种状态有内容可画。
 * `Done` 画出来是一张空卡片、`Idle` 什么都没有——这两种都不渲染。
 */
private fun SongDataSync.SyncState.isProgressCardState(): Boolean = when (this) {
    is SongDataSync.SyncState.Checking,
    is SongDataSync.SyncState.Downloading,
    is SongDataSync.SyncState.Failed,
    -> true
    else -> false
}

/** 中二侧进度卡是否该出现（同上：`Done` / `Idle` 不渲染，避免「等待同步…」常驻）。 */
private fun ChuniSongSync.SyncState.isProgressCardState(): Boolean = when (this) {
    is ChuniSongSync.SyncState.Syncing,
    is ChuniSongSync.SyncState.Failed,
    -> true
    else -> false
}

/**
 * 舞萌曲库刷新进度卡（曲目页置顶）：
 * - Checking → 不定态动画条「正在检查曲库更新」；
 * - Downloading → 真实进度条（received/total，total 未知时退化为动画条）「正在下载最新曲目库」；
 * - Failed → 红色错误提示（外层 3 秒后自动隐藏卡片）；
 * - Done → 外层立即隐藏，不会渲染到这里。
 */
@Composable
private fun SongsSyncProgressCard(state: SongDataSync.SyncState) {
    Card(modifier = (Modifier.fillMaxWidth())) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (state) {
                    is SongDataSync.SyncState.Checking -> {
                        Text(
                            text = "正在检查曲库更新…",
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    is SongDataSync.SyncState.Downloading -> {
                        val totalMb = state.total / (1024f * 1024f)
                        val receivedMb = state.received / (1024f * 1024f)
                        Text(
                            text = if (state.total > 0) {
                                "正在下载最新曲目库  %.1f / %.1f MB".format(receivedMb, totalMb)
                            } else {
                                "正在下载最新曲目库  %.1f MB".format(receivedMb)
                            },
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    is SongDataSync.SyncState.Failed -> {
                        Text(
                            text = "曲库刷新失败",
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    else -> Unit
                }
            }
            if (state is SongDataSync.SyncState.Failed) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.message,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                Spacer(Modifier.height(10.dp))
                when (state) {
                    is SongDataSync.SyncState.Downloading, is SongDataSync.SyncState.Checking ->
                        SyncProgressBar(
                            progress = (state as? SongDataSync.SyncState.Downloading)
                                ?.takeIf { it.total > 0 }
                                ?.let { it.received.toFloat() / it.total },
                        )
                    else -> Unit
                }
            }
        }
    }
}

/**
 * 中二节奏曲库刷新进度卡（与舞萌 [SongsSyncProgressCard] 并列展示，曲目页刷新时两边同时跑）。
 *
 * 三个阶段各有一条文案，下载阶段拿到字节数就走定态进度条，
 * 入库 / 补物量阶段（无总量可算）走不定态动画条。
 */
@Composable
private fun ChuniSongsSyncProgressCard(state: ChuniSongSync.SyncState) {
    Card(modifier = (Modifier.fillMaxWidth())) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            val syncing = state as? ChuniSongSync.SyncState.Syncing
            Text(
                text = when {
                    syncing != null -> chuniStageText(syncing)
                    state is ChuniSongSync.SyncState.Failed -> "中二节奏曲库刷新失败"
                    else -> "中二节奏曲库 等待同步…"
                },
                style = MiuixTheme.textStyles.body1,
                color = if (state is ChuniSongSync.SyncState.Failed) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurface
                },
            )
            if (state is ChuniSongSync.SyncState.Failed) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.message,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else if (syncing != null) {
                Spacer(Modifier.height(10.dp))
                SyncProgressBar(
                    progress = syncing
                        .takeIf { it.stage == ChuniSongSync.STAGE_DOWNLOAD && it.total > 0 }
                        ?.let { it.received.toFloat() / it.total },
                )
            }
        }
    }
}

/** 中二曲库同步各阶段的展示文案。 */
private fun chuniStageText(state: ChuniSongSync.SyncState.Syncing): String {
    if (state.stage != ChuniSongSync.STAGE_DOWNLOAD) {
        return when (state.stage) {
            ChuniSongSync.STAGE_IMPORT -> "正在写入中二节奏曲库…"
            ChuniSongSync.STAGE_NOTES -> "正在补齐中二谱面物量…"
            else -> "正在同步中二节奏曲库…"
        }
    }
    val receivedMb = state.received / (1024f * 1024f)
    val totalMb = state.total / (1024f * 1024f)
    return if (state.total > 0) {
        "正在下载中二节奏曲库  %.1f / %.1f MB".format(receivedMb, totalMb)
    } else {
        "正在下载中二节奏曲库  %.1f MB".format(receivedMb)
    }
}

/**
 * 同步进度条：progress 非空时为定态进度条（带平滑动画），
 * 为空时为不定态来回滑动动画条（「无法获取进度」的兜底形态）。
 */
@Composable
private fun SyncProgressBar(progress: Float?) {
    if (progress != null) {
        val animated by animateFloatAsState(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 200),
            label = "syncProgress",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.15f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MiuixTheme.colorScheme.primary),
            )
        }
    } else {
        val transition = rememberInfiniteTransition(label = "syncIndeterminate")
        val offset by transition.animateFloat(
            initialValue = -1.2f,
            targetValue = 3.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300, easing = LinearEasing),
            ),
            label = "syncIndeterminateOffset",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.15f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.3f)
                    .height(6.dp)
                    .graphicsLayer { translationX = offset * size.width }
                    .clip(RoundedCornerShape(3.dp))
                    .background(MiuixTheme.colorScheme.primary),
            )
        }
    }
}

/**
 * 歌曲行（4.0）：封面 + 歌名（SD/DX 贴图跟在标题后）+ 曲师 · 流派 + 各难度等级。
 *
 * 排布从「一卡一首」改为**扁平行 + 发丝线**（见 [KibaSongRow]），一屏多放两三首；
 * 封面流派描边、SD/DX 贴图、难度等级徽章全部沿用原素材，只压缩了徽章里的难度名
 * （MASTER → MAS，颜色不变，舞萌玩家按色认档）。
 *
 * 交互：单击进歌曲详情；**长按弹出 miuix 小菜单**（[OverlayListPopup]，非 dialog）——
 * 显示歌曲详情 / 复制歌曲名 / 播放歌曲 / 加入歌单。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SongCard(
    song: SongWithChartsEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val menu = rememberSongCardMenuState()
    val context = LocalContext.current
    // 虚拟曲（超前分类）真实 tag：下架曲 / 超前 / 非国服 / 日限，替代旧版统一写死的「超前」。
    // 虚拟曲 id >= VIRTUAL_ID_BASE，按 id 反查 dxrating 曲目后走 offlineTagKind 判定；
    // 本地曲库 id 传空集——虚拟曲本来就是国服缺失曲，其 dxrating ids 不会命中国服库。
    val advanceTagLabel by produceState(initialValue = "", key1 = song.songData.id) {
        value = if (song.songData.id >= DxRatingInfo.VIRTUAL_ID_BASE) {
            DxRatingInfo.songTagKindById(context, song.songData.id, emptySet()).label
        } else ""
    }
    // 展开式转场来源：记住行自身的窗口矩形，点击时上报给 pushPage 消费（高级动画闸门另控）
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val openDetail = {
        cardCoords?.let { PageTransitionSource.offer(it.boundsInWindow()) }
        onClick()
    }

    Box(modifier = modifier.fillMaxWidth()) {
        KibaSongRow(
            cover = {
                CoverFrame(
                    songId = song.songData.id,
                    imageUrl = song.songData.imageUrl,
                    genre = song.songData.genre,
                    size = KibaDimens.coverRow,
                )
            },
            title = song.songData.title,
            trailing = {
                // 超前分类曲目（虚拟曲）：显示真实 tag（下架曲 / 超前 / 非国服 / 日限）
                if (advanceTagLabel.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(
                                MiuixTheme.colorScheme.primary.copy(alpha = 0.16f),
                                RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = advanceTagLabel,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                ChartTypeChip(type = song.songData.type)
            },
            meta = buildString {
                // 曲师 = 歌曲艺术家（artist），不是谱师（charter）；直接展示名字不加前缀
                val artist = song.songData.artist.takeIf { it.isNotBlank() && it != "-" }
                if (artist != null) {
                    append(artist)
                    append(" · ")
                }
                append(song.songData.genre)
            },
            chips = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    song.charts.sortedBy { it.difficultyType.ordinal }.forEach { chart ->
                        DifficultyChip(
                            text = "${difficultyShortLabel(chart.difficultyType)} ${chart.level}",
                            color = difficultyColor(chart.difficultyType),
                        )
                    }
                }
            },
            onClick = openDetail,
            onLongClick = {
                menu.show(song.songData.id, song.songData.title) { openDetail() }
            },
            onPositioned = { cardCoords = it },
        )

        // ── 长按小菜单 + 加入歌单弹层（共享宿主统一渲染，见 SongCardMenuHost）──
        SongCardMenuHost(menu, anchorRect = { cardCoords?.boundsInWindow() ?: Rect.Zero })
    }
}

/**
 * 刷新收尾提示卡（舞萌 / 中二各一张，右上角 × 可关闭）。
 *
 * 进度卡在终态一律不渲染，而「舞萌无新版本」时刷新只是一次版本比较，几十毫秒就结束——
 * 用户点了刷新却什么都看不到，观感就是「按钮没反应」。这张卡把结果留在列表顶部，
 * 直到用户主动关闭；失败也走同一张卡（标题走主题色 + 具体原因在副标题）。
 */
@Composable
private fun RefreshNoticeCard(
    notice: SongRefreshSession.RefreshNotice,
    onDismiss: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notice.title,
                    style = MiuixTheme.textStyles.body1,
                    color = if (notice.success) {
                        MiuixTheme.colorScheme.onSurface
                    } else {
                        MiuixTheme.colorScheme.primary
                    },
                )
                if (notice.detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = notice.detail,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "关闭提示",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * GlassSearchOverlay 的搜索结果内容：接收当前 query，按当前游戏查对应曲库。
 *
 * 数据源与主列表同源（各自 repo），但**不走 [collectAsStateCached] 的进程快照**——
 * 搜索结果频繁随输入变化，污染快照会让从详情返回的主列表首帧闪现搜索结果。
 * 查询口径沿用主列表：舞萌搜歌名 / 别名 / ID（`isMatchAlias` + `isMatchSongId`），
 * 中二走 `searchChuniSongsWithCharts`。空 query 返回全量（repo 在空串时不过滤）。
 * 排序与主列表一致（用户选的 sortMode），中二同样把 World's End 沉到尾部。
 */
@Composable
private fun SearchResultContent(
    query: String,
    gameType: GameType,
    sortMode: SongSortMode,
    listState: LazyListState,
    onSongClick: (SongWithChartsEntity) -> Unit,
    onChuniSongClick: (ChuniSongWithCharts) -> Unit,
) {
    val repo = remember {
        SongWithChartRepository.getInstance(AppDataBase.getInstance().songWithChartDao())
    }
    val chuniRepo = remember {
        ChuniSongWithChartRepository.getInstance(AppDataBase.getInstance().chuniSongWithChartDao())
    }
    val maimaiSearchCache = remember { SongSortSnapshotCache<SongWithChartsEntity>() }
    val chuniSearchCache = remember { SongSortSnapshotCache<ChuniSongWithCharts>() }

    // 搜索栏 + 状态栏占顶部，结果列表从这里开始，避免被玻璃搜索栏盖住。
    val density = LocalDensity.current
    val topPad = with(density) {
        WindowInsets.statusBars.getTop(this).toDp() +
            GlassSearchOverlayDefaults.BarHeight +
            GlassSearchOverlayDefaults.VerticalPadding * 2 + 12.dp
    }

    if (gameType == GameType.MAIMAI) {
        val flow = remember(query) {
            repo.searchSongsWithCharts(
                searchText = query,
                genreList = emptyList(),
                versionList = emptyList(),
                selectLevel = null,
                sequencing = null,
                ds = null,
                isFavor = false,
                isMatchAlias = true,
                isMatchCharter = false,
                isMatchSongId = true,
            ).asFlow()
        }
        val songs by flow.collectAsState(initial = emptyList())
        val sorted = rememberPreparedSongs(
            source = songs,
            mode = sortMode,
            cache = maimaiSearchCache,
            initial = songs,
        ) { list -> list.sortedBySongMode(sortMode, ::maimaiSongSortKey) }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = topPad,
                start = 16.dp,
                end = 16.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (songs.isEmpty()) {
                item(key = "empty") {
                    EmptyStateCard(
                        icon = MiuixIcons.Search,
                        text = if (query.isBlank()) "曲库为空" else "没有匹配「$query」的曲目",
                    )
                }
            } else {
                item(key = "summary") {
                    ListSummaryRow(count = sorted.size, trailing = sortMode.label.substringBefore("（"))
                }
                items(items = sorted, key = { it.songData.id }) { song ->
                    SongCard(song = song, onClick = { onSongClick(song) })
                }
            }
        }
    } else {
        val flow = remember(query) {
            chuniRepo.searchChuniSongsWithCharts(searchText = query, isFavor = false).asFlow()
        }
        val songs by flow.collectAsState(initial = emptyList())
        val sorted = rememberPreparedSongs(
            source = songs,
            mode = sortMode,
            cache = chuniSearchCache,
            initial = songs,
        ) { list -> list.sortedBySongMode(sortMode, ::chuniSongSortKey) }
        val normal = remember(sorted) {
            sorted.filter { s -> s.charts.none { it.difficultyIndex == ChuniDiffType.WORLD_END.ordinal } }
        }
        val we = remember(sorted) {
            sorted.filter { s -> s.charts.any { it.difficultyIndex == ChuniDiffType.WORLD_END.ordinal } }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = topPad,
                start = 16.dp,
                end = 16.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (normal.isEmpty() && we.isEmpty()) {
                item(key = "empty") {
                    EmptyStateCard(
                        icon = MiuixIcons.Search,
                        text = if (query.isBlank()) "中二曲库为空" else "没有匹配「$query」的中二曲目",
                    )
                }
            } else {
                item(key = "summary") {
                    ListSummaryRow(count = normal.size + we.size, trailing = sortMode.label.substringBefore("（"))
                }
                items(items = normal, key = { it.song.id }) { song ->
                    ChuniSongCard(song = song, onClick = { onChuniSongClick(song) })
                }
                if (we.isNotEmpty()) {
                    item(key = "we_title") {
                        SectionTitle("World's End", trailing = "${we.size} 首")
                    }
                    items(items = we, key = { it.song.id }) { song ->
                        ChuniSongCard(song = song, onClick = { onChuniSongClick(song) })
                    }
                }
            }
        }
    }
}
