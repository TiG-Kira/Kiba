package com.kira.kiba.ui.me

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.geometry.Rect
import com.kira.kiba.ui.common.rememberGlassMenuAnchorRect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.account.DivingFishAccount
import com.kira.kiba.core.account.RatingHistory
import com.kira.kiba.core.account.formatRatingValue
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChartEntity
import com.kira.kiba.core.db.entity.RecordEntity
import com.kira.kiba.core.db.entity.SongDataEntity
import com.kira.kiba.core.best50.Best50ImageBuilder
import com.kira.kiba.core.best50.Best50ImageService
import com.kira.kiba.core.best50.GeneratedImage
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.VersionReleaseGate
import com.kira.kiba.core.share.ShareService
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.material.KibaGlassDialog
import kotlinx.coroutines.launch
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.HGap
import com.kira.kiba.ui.common.InfoPill
import com.kira.kiba.ui.common.ListSnapshotCache
import com.kira.kiba.ui.common.SongCardMenuHost
import com.kira.kiba.ui.common.rememberSongCardMenuState
import com.kira.kiba.ui.common.kibaPressScale
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.difficultyLabel
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.common.RatingTrendCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * Best 50 页（官方口径 sd 35 + dx 15，ra 之和即 DX Rating）。
 * 数据源：绑定查分器后水鱼服务端下发的官方 B50；未绑定时引导去「我」页面授权。
 *
 * 歌曲卡与「生成 Best 50 图片」的单曲贴图同一套视觉（见 [Best50Tile]），
 * 按屏幕宽度自适应一行列数；点击进入该歌曲的歌曲详情页。
 */
/** B50 页数据状态：加载中 / 已就绪（produceState 在 IO 线程读缓存）。 */
private sealed interface B50UiState {
    data object Loading : B50UiState
    data class Done(val b50: DivingFishAccount.Best50) : B50UiState
}

/**
 * B50 页状态快照（进程级）：从歌曲详情返回 / 从主页重新进入时首帧即渲染上次的
 * 数据，否则 LazyVerticalGrid 空测量会把恢复出的滚动位置钳回 0
 * （详见 [ListSnapshotCache]；行为对齐 ScoreQueryStateCache / PlateQueryStateCache）。
 * 滚动位置只在「返回详情」场景恢复：push 进本页时由 KibaMainScreen 归零，
 * 从账户页新进入始终从顶部开始（数据快照保留，加载期间先渲染上次内容）。
 */
object Best50StateCache {
    /** 上次成功加载的 B50 数据；null 表示本会话从未加载成功（进页仍显示加载态）。 */
    var b50: DivingFishAccount.Best50? = null

    /** DX 满分表（notes × 3）快照。 */
    var charts: List<ChartEntity> = emptyList()

    /** 曲库（版本 tag / 流派用）快照。 */
    var songs: List<SongDataEntity> = emptyList()

    var scrollIndex = 0
    var scrollOffset = 0
}

@Composable
fun Best50Screen(
    scrollBehavior: ScrollBehavior,
    onOpenSong: (songId: Int) -> Unit = {},
) {
    val account by DivingFishAccount.state.collectAsState()
    val cache = Best50StateCache

    // ── 异步加载：进页先显示加载态，缓存读完后渲染卡片；账号刷新后重读。
    //    首帧用进程级快照兜底：返回 / 重进时立即渲染上次数据，滚动位置才不会被钳回 0 ──
    val b50State by produceState<B50UiState>(
        initialValue = cache.b50?.let { B50UiState.Done(it) } ?: B50UiState.Loading,
        account.recordCount,
    ) {
        value = B50UiState.Loading
        val result = runCatching {
            withContext(Dispatchers.Default) { DivingFishAccount.best50() }
        }.getOrDefault(DivingFishAccount.Best50())
        value = B50UiState.Done(result)
    }
    val b50Loading = b50State is B50UiState.Loading
    val b50 = (b50State as? B50UiState.Done)?.b50 ?: DivingFishAccount.Best50()
    val old = b50.old
    val new = b50.new
    val total = b50.rating
    // 数据稳定后发布快照（重进 / 返回首帧用）
    LaunchedEffect(b50State) {
        (b50State as? B50UiState.Done)?.b50?.takeIf { it.old.isNotEmpty() || it.new.isNotEmpty() }
            ?.let { cache.b50 = it }
    }

    // DX 满分表（notes 总数 × 3）：贴图右下的 DX 分/满分 与 星标 都要用
    val charts by produceState<List<ChartEntity>>(initialValue = cache.charts) {
        value = runCatching {
            AppDataBase.getInstance().chartDao().getAllChartsList()
        }.getOrDefault(emptyList())
    }
    LaunchedEffect(charts) { cache.charts = charts }
    val fullScoreByKey = remember(charts) {
        charts.associate { (it.songId to it.difficultyType.ordinal) to it.notesTotal * 3 }
    }

    // 曲库（版本 tag 用：拉伸空白区显示歌曲所属版本）
    val songsById by produceState<Map<Int, SongDataEntity>>(
        initialValue = cache.songs.associateBy { it.id },
    ) {
        value = runCatching {
            AppDataBase.getInstance().songDao().getAllSongsList().associateBy { it.id }
        }.getOrDefault(emptyMap())
    }
    LaunchedEffect(songsById) { cache.songs = songsById.values.toList() }

    // ── 一行一首：固定单列，贴图九宫格拉长到整行宽（详见 Best50Tile）──
    val columns = 1

    // ── 生成 Best 50 图片（暂存缓存，可显式存相册 / 分享）──
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saveMsg by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<GeneratedImage?>(null) }

    // ── Best15 新口径公告卡：随本版本上线即显示，不按日期门控；文案分两阶段 ──
    // 阶段由「舞萌DX 2027」运营日（VersionReleaseGate）划分：运营日前=「即将调整」(1)，
    // 当天起=「已调整」(2)。关闭标记按阶段记录——「即将调整」阶段关掉的卡片，
    // 切到「已调整」阶段会重新出现（允许再次关闭），保证用户两个阶段口径都看到过。
    val b15NoticePhase = if (VersionReleaseGate.isVersionVisible("舞萌dx 2027")) 2 else 1
    var b15DismissedPhase by remember { mutableStateOf(SpUtil.getB15NoticeDismissedPhase()) }

    // 滚动位置：初始值来自进程级快照；离开页面时写回（push 详情 / 切 tab 即触发）
    val gridState = rememberLazyGridState(cache.scrollIndex, cache.scrollOffset)
    DisposableEffect(Unit) {
        onDispose {
            cache.scrollIndex = gridState.firstVisibleItemIndex
            cache.scrollOffset = gridState.firstVisibleItemScrollOffset
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                b50Loading -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                    LoadingCard(text = "正在加载 Best 50…")
                }
                old.isEmpty() && new.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyStateCard(
                        text = if (account.bound) {
                            "还没有成绩数据\n可在「我」页面下拉刷新，或稍后重试"
                        } else {
                            "查看 Best 50 需要先绑定查分器\n请到「我」页面通过水鱼 OAuth 完成授权"
                        },
                    )
                }
                else -> {
                if (b15DismissedPhase != b15NoticePhase) {
                    item(key = "b15_rule_notice", span = { GridItemSpan(maxLineSpan) }) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (b15NoticePhase == 2) {
                                            "Best 15 口径已调整"
                                        } else {
                                            "Best 15 口径即将调整"
                                        },
                                        style = MiuixTheme.textStyles.subtitle,
                                        color = MiuixTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (b15NoticePhase == 2) {
                                            "自「舞萌DX 2027」版本起，新曲 Best 15 的统计范围调整为：" +
                                                "最新两个版本（舞萌DX 2027 与 2026）的全部歌曲，" +
                                                "按歌曲 Rating 从高到低排序取前 15 首。" +
                                                "本页数据以查分器（水鱼 / 落雪）下发口径为准。"
                                        } else {
                                            "自「舞萌DX 2027」版本（2026-12-16）运营起，新曲 Best 15 " +
                                                "的统计范围将调整为：最新两个版本（舞萌DX 2027 与 2026）" +
                                                "的全部歌曲，按歌曲 Rating 从高到低排序取前 15 首。" +
                                                "届时由查分器（水鱼 / 落雪）承接，本页数据随之切换。"
                                        },
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(
                                    text = "知道了",
                                    onClick = {
                                        SpUtil.setB15NoticeDismissedPhase(b15NoticePhase)
                                        b15DismissedPhase = b15NoticePhase
                                    },
                                )
                            }
                        }
                    }
                }
                item(key = "save", span = { GridItemSpan(maxLineSpan) }) {
                    Card(modifier = (Modifier.fillMaxWidth())) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when {
                                    saving -> "正在生成图片…"
                                    saveMsg != null -> saveMsg!!
                                    else -> "生成 Best 50 图片（暂存缓存，可存相册 / 分享）"
                                },
                                style = MiuixTheme.textStyles.body2,
                                color = if (saveMsg?.contains("失败") == true) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = if (saving) "生成中" else "生成图片",
                                enabled = !saving && (old.isNotEmpty() || new.isNotEmpty()),
                                onClick = {
                                    if (!saving) {
                                        saving = true
                                        saveMsg = null
                                        scope.launch {
                                            val img = Best50ImageService.generate(
                                                context = context,
                                                old = b50.old,
                                                new = b50.new,
                                                nickname = account.nickname.ifBlank { "Kiba" },
                                                rating = b50.rating,
                                            )
                                            if (img != null) {
                                                pending = img
                                            } else {
                                                saveMsg = "生成失败：${
                                                    Best50ImageBuilder.lastError.ifBlank { "图片绘制异常" }
                                                }"
                                            }
                                            saving = false
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
                    // 顶部换成游戏同款「姓名框」：头像 + DX 评分徽章 + 玩家名 + 称号条
                    // （称号条内文 = B35 / B15 独立 Rating）。渲染器与导出图共用。
                    NamePlateCard(
                        nickname = account.nickname.ifBlank { "Kiba" },
                        rating = total,
                        oldRa = b50.oldRa,
                        newRa = b50.newRa,
                    )
                }
                item(key = "trend", span = { GridItemSpan(maxLineSpan) }) {
                    // Rating 历史曲线：**只画当前数据源自己的桶**——水鱼 / 落雪 / 机台直连
                    // 三套口径不同，混在一条线上会出现对不上的台阶。
                    // 机台直连源走独立桶 maimai:direct。
                    // 无记录（还没同步过成绩）不占位——空曲线卡只会让人困惑。
                    val maimaiSource by SpUtil.maimaiSourceFlow.collectAsState()
                    val directActive = com.kira.kiba.core.host.AppExtensions
                        .activeExtraSource(GameType.MAIMAI) != null
                    val history = if (directActive) {
                        com.kira.kiba.core.account.RatingHistory.entriesByKey("maimai:direct")
                    } else {
                        com.kira.kiba.core.account.RatingHistory.entries(GameType.MAIMAI, maimaiSource)
                    }.collectAsState()
                    if (history.value.isNotEmpty()) {
                        RatingTrendCard(
                            title = "Rating 变化曲线（${if (directActive) "机台" else maimaiSource.shortLabel}）",
                            entries = history.value,
                            subtitle = "本地记录 ${history.value.size} 次",
                            valueText = { formatRatingValue(GameType.MAIMAI, it) },
                        )
                    }
                    // 机台直连源：上次更新时间提示（数据只在手动提供二维码刷新时更新）
                    if (directActive) {
                        val lastUpdate = com.kira.kiba.core.host.AppExtensions
                            .directLastUpdate(GameType.MAIMAI)
                        if (lastUpdate > 0) {
                            Text(
                                text = "机台数据上次更新：${
                                    java.text.SimpleDateFormat(
                                        "MM-dd HH:mm",
                                        java.util.Locale.getDefault(),
                                    ).format(java.util.Date(lastUpdate))
                                }（每次更新需提供新的机台二维码）",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            )
                        }
                    }
                }
                if (new.isNotEmpty()) {
                    item(key = "new_title", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "新曲 ${new.size}（当前版本，Best15）",
                            style = MiuixTheme.textStyles.subtitle,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    itemsIndexed(
                        items = new,
                        key = { _, r -> "b50_new_${r.songId}_${r.levelIndex}_${r.type}" },
                    ) { index, r ->
                        Best50TileCard(
                            rank = index + 1,
                            listSize = new.size,
                            record = r,
                            fullScore = fullScoreByKey[r.songId to r.levelIndex] ?: 0,
                            version = songsById[r.songId]?.from ?: "",
                            genre = songsById[r.songId]?.genre ?: "",
                            onClick = { onOpenSong(r.songId) },
                        )
                    }
                }
                if (old.isNotEmpty()) {
                    item(key = "old_title", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "旧曲 ${old.size}（Best35）",
                            style = MiuixTheme.textStyles.subtitle,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    itemsIndexed(
                        items = old,
                        key = { _, r -> "b50_old_${r.songId}_${r.levelIndex}_${r.type}" },
                    ) { index, r ->
                        Best50TileCard(
                            rank = index + 1,
                            listSize = old.size,
                            record = r,
                            fullScore = fullScoreByKey[r.songId to r.levelIndex] ?: 0,
                            version = songsById[r.songId]?.from ?: "",
                            genre = songsById[r.songId]?.genre ?: "",
                            onClick = { onOpenSong(r.songId) },
                        )
                    }
                }
            }
        }
    }
}
    // ── 生成完成：保存到相册 / 分享 选择弹层 ──
    val img = pending
    if (img != null) {
        KibaGlassDialog(
            show = true,
            title = "Best 50 图片",
            summary = "图片已生成到缓存，选择保存方式：",
            onDismissRequest = { pending = null },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = { pending = null })
                Spacer(Modifier.width(8.dp))
                TextButton(text = "保存到相册", onClick = {
                    val uri = Best50ImageService.saveToGallery(context, img)
                    saveMsg = if (uri != null) "已保存到相册：Pictures/Kiba/${img.displayName}" else "保存失败：无法写入相册"
                    pending = null
                })
                Spacer(Modifier.width(8.dp))
                TextButton(text = "分享", onClick = {
                    val ok = ShareService.shareFile(context, img.file, img.displayName)
                    if (!ok) saveMsg = "分享失败"
                    pending = null
                })
            }
        }
    }
}

/** 加载态卡片：小旋转环 + 提示文字（Best 50 数据异步加载期间显示）。 */@Composable
private fun LoadingCard(text: String) {
    Card(modifier = (Modifier.fillMaxWidth())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            val angle by rememberInfiniteTransition(label = "b50spin").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
                label = "b50angle",
            )
            val spinnerColor = MiuixTheme.colorScheme.primary
            Canvas(modifier = Modifier.size(18.dp)) {
                rotate(angle) {
                    drawArc(
                        color = spinnerColor,
                        startAngle = 0f,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * Best 50 贴图卡：单曲贴图（[Best50Tile]）包在可点击卡片里。
 * 点击进入歌曲详情页（与旧版行卡行为一致）；一行一首，贴图九宫格拉长到整行宽。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Best50TileCard(
    rank: Int,
    listSize: Int,
    record: RecordEntity,
    fullScore: Int,
    version: String,
    genre: String,
    onClick: () -> Unit,
) {
    // 长按菜单（与曲目页 SongCard 同款：详情 / 复制歌名 / 播放 / 加入歌单）
    val menu = rememberSongCardMenuState()
    val interaction = remember { MutableInteractionSource() }
    val menuAnchor = rememberGlassMenuAnchorRect()
    // 弹层宿主必须与卡片同处一个布局节点：miuix ListPopupLayout 拿其内部隐形
    // Spacer 的「父布局节点」当 anchor，平铺在 item 里时父节点会上溯到 LazyColumn，
    // 菜单就不贴卡且左缘对齐 —— 包一层 Box 让父节点 = 卡片矩形（与曲目页同款）
    Box(modifier = Modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { menuAnchor.rect = it.boundsInWindow() }
                .kibaPressScale(interaction)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                    onLongClick = {
                        menu.show(record.songId, record.title) { onClick() }
                    },
                ),
        ) {
            Box(modifier = Modifier.padding(4.dp)) {
                Best50Tile(
                    record = record,
                    fullScore = fullScore,
                    rankNum = rank,
                    listSize = listSize,
                    version = version,
                    genre = genre,
                )
            }
        }
        SongCardMenuHost(menu, anchorRect = { menuAnchor.rect })
    }
}

/**
 * 成绩记录快照（进程级）：从歌曲详情返回时首帧即渲染上次的成绩列表，
 * 否则 LazyColumn 空测量会把恢复出的滚动位置钳回 0（详见 [ListSnapshotCache]）。
 */
object RecordsListCache : ListSnapshotCache<List<RecordEntity>>(emptyList())

