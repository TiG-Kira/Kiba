package com.kira.kiba.ui.songdetail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.asFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.kira.kiba.core.data.DxRatingInfo
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChartEntity
import com.kira.kiba.core.db.entity.RecordEntity
import com.kira.kiba.core.db.entity.SongDataEntity
import android.widget.Toast
import com.kira.kiba.core.playback.SongPlaybackController
import com.kira.kiba.ui.material.KibaGlassDialog
import com.kira.kiba.core.stats.SongRating
import com.kira.kiba.core.utils.CoverSources
import com.kira.kiba.ui.common.ChartTypeChip
import com.kira.kiba.ui.common.DifficultyChip
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.HGap
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.VGap
import com.kira.kiba.ui.common.RankBadge
import com.kira.kiba.ui.common.ComboBadge
import com.kira.kiba.ui.common.SyncBadge
import com.kira.kiba.ui.common.SongVersionLogo
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.difficultyLabel
import com.kira.kiba.ui.common.pageContentPadding
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * 歌曲详情页（对标 MaimaiData SongDetailActivity + SongLevelFragment，Compose 化）：
 * - 头部信息卡：类型贴图 + 2×2 信息网格（BPM / 流派 / 版本 / 编号），需解锁仅在锁定时显示；
 * - 别名 chips（alias 表实时刷新）；
 * - 各难度谱面卡（可点击进谱面详情）：定数（含旧定数升降提示）、谱师、notes 构成、
 *   BREAK 扣分线、单曲 Rating 档位表、本地成绩（达成率 / ra / DX 分数 / FC / FS）。
 */
@Composable
fun SongDetailScreen(
    songId: Int,
    scrollBehavior: ScrollBehavior,
    onOpenChart: (songId: Int, difficultyOrdinal: Int) -> Unit,
    onOpenPlayer: () -> Unit = {},
) {
    val db = remember { AppDataBase.getInstance() }
    val context = LocalContext.current

    // 歌曲 + 谱面：一次性挂载加载（详情页粒度）
    val song by produceState<SongDataEntity?>(initialValue = null) {
        value = runCatching { db.songDao().getAllSongsList().firstOrNull { it.id == songId } }
            .getOrNull()
    }
    val charts by produceState<List<ChartEntity>>(initialValue = emptyList()) {
        value = runCatching { db.chartDao().getChartsBySongId(songId) }.getOrDefault(emptyList())
    }
    // 别名 / 本地成绩：LiveData → Flow 响应式
    val aliases by remember(songId) {
        db.aliasDao().getAliasListBySongId(songId).asFlow()
    }.collectAsState(initial = emptyList())
    val records by remember(songId) {
        db.recordDao().getRecordsBySongId(songId).asFlow()
    }.collectAsState(initial = emptyList())

    val currentSong = song
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        if (currentSong == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = pageContentPadding(withNavBar = false),
            ) {
                item {
                    if (charts.isEmpty()) {
                        EmptyStateCard(
                            text = "歌曲加载中…\n若持续无数据，请先到「设置 → 曲库更新」同步曲库",
                        )
                    }
                }
            }
            return@Scaffold
        }

        // dxrating 需解锁：produceState 必须放在 LazyColumn 之外（普通 Composable 作用域）。
        // 放进 item{} 的 LazyListScope 会在部分机型上于组合阶段抛异常导致闪退；
        // 谱面详情页的 chartInfo 早已按此规则放置，这里对齐。producer 内再兜底一次。
        val isLocked by produceState(
            initialValue = false,
            key1 = currentSong.id,
        ) {
            value = runCatching { DxRatingInfo.isLocked(context, currentSong.id) }
                .getOrDefault(false)
        }

        // dxrating 附加元数据：对应标准版本 + 超前/日限/非国服 tag + 谱面页 URL。
        // 打开「显示超前谱面信息」才计算 tag（否则全部按 NONE，观感与改动前一致）。
        data class DxMeta(
            val standardVersion: String?,
            val songTag: DxRatingInfo.TagKind,
            val chartTags: Map<Int, DxRatingInfo.TagKind>,
            val pageUrl: String?,
        )
        val showAdvance = remember { com.kira.kiba.core.utils.SpUtil.isShowAdvanceCharts() }
        val dxMeta by produceState(
            initialValue = DxMeta(null, DxRatingInfo.TagKind.NONE, emptyMap(), null),
            key1 = currentSong.id,
            key2 = showAdvance,
        ) {
            value = runCatching {
                val stdVer = DxRatingInfo.standardVersion(context, currentSong.id)
                val url = DxRatingInfo.songPageUrl(context, currentSong.id)
                if (showAdvance) {
                    val localIds = db.songDao().getAllSongsList()
                        .map { it.id }.toSet()
                    val songTag = DxRatingInfo.songTagKindById(context, currentSong.id, localIds)
                    val tags = charts.associate { ch ->
                        ch.difficultyType.ordinal to DxRatingInfo.chartTagKind(
                            context, currentSong.id, ch.difficultyType, localIds,
                        )
                    }
                    DxMeta(stdVer, songTag, tags, url)
                } else {
                    DxMeta(stdVer, DxRatingInfo.TagKind.NONE, emptyMap(), url)
                }
            }.getOrElse {
                DxMeta(null, DxRatingInfo.TagKind.NONE, emptyMap(), null)
            }
        }

        // 4.3.16 歌曲上线情况：来自 dxrating 快照的四服可游玩状态（虚拟曲按 mainId 反查）。
        val serverStatuses by produceState(
            initialValue = emptyList<DxRatingInfo.ServerStatus>(),
            key1 = currentSong.id,
        ) {
            value = runCatching { DxRatingInfo.serverStatuses(context, currentSong.id) }
                .getOrDefault(emptyList())
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 信息卡：类型贴图（maimai 原生 DX/SD 元素）+ 2×2 信息网格 ──
            item(key = "tags") {
                Card(modifier = (Modifier.fillMaxWidth())) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        // 头行：类型贴图（DX/标准） + 超前/解锁 tag；曲目编号挪到本行右侧。
                        // 右侧编号 tag 与数字紧贴卡片右缘，和左侧贴图左右间距视觉对齐。
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ChartTypeChip(type = currentSong.type)
                            if (dxMeta.songTag != DxRatingInfo.TagKind.NONE) {
                                Spacer(Modifier.width(6.dp))
                                AdvanceTagChip(dxMeta.songTag.label)
                            }
                            Spacer(Modifier.weight(1f))
                            if (isLocked) {
                                MetaChip("需解锁 · DXRating")
                                Spacer(Modifier.width(6.dp))
                            }
                            // 编号 tag + 右侧编号数字
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MetaChip("编号")
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${currentSong.id}",
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        // 2×2 对称四方框：BPM / 流派 / 版本 / 对应标准版本。
                        // 值文字允许多行完整显示；同一行的框体 height(IntrinsicSize.Max)+fillMaxHeight
                        // 使较矮者与较高者等高延伸，保持整行观感对齐。
                        Row(
                            modifier = Modifier.height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InfoTile("BPM", "${currentSong.bpm}", Modifier.weight(1f).fillMaxHeight())
                            InfoTile("流派", currentSong.genre, Modifier.weight(1f).fillMaxHeight())
                        }
                        Spacer(Modifier.height(8.dp))
                        val stdVer = dxMeta.standardVersion
                        if (stdVer == null) {
                            // FiNALE(含)以前的在架曲：无「对应标准版本」，版本框独占一横行
                            VersionTile(
                                label = "版本",
                                value = if (SongVersionLogo.isAdvance(currentSong.from, dxMeta.songTag)) "超前" else currentSong.from,
                                logoRes = SongVersionLogo.cnVersion(currentSong.from),
                                isNew = SongVersionLogo.isAdvance(currentSong.from, dxMeta.songTag),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Row(
                                modifier = Modifier.height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // 版本框：国服版本贴图（超前用 NEW 徽章）
                                VersionTile(
                                    label = "版本",
                                    value = if (SongVersionLogo.isAdvance(currentSong.from, dxMeta.songTag)) "超前" else currentSong.from,
                                    logoRes = SongVersionLogo.cnVersion(currentSong.from),
                                    isNew = SongVersionLogo.isAdvance(currentSong.from, dxMeta.songTag),
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                                // 对应标准版本框：dxrating 版本贴图
                                VersionTile(
                                    label = "对应标准版本",
                                    value = stdVer,
                                    logoRes = SongVersionLogo.standardVersion(stdVer),
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    }
                }
            }

            // ── 乐曲播放（音源：落雪整轨 mp3，详见 SongPlaybackController）──
            item(key = "play") {
                val playerState by SongPlaybackController.state.collectAsState()
                // 超前曲（虚拟曲）国服无音源，隐藏播放入口，避免点了无声/报错。
                val isVirtual = currentSong.id >= DxRatingInfo.VIRTUAL_ID_BASE
                val isCurrent = playerState.track?.songId == currentSong.id
                val isPlayingThis = isCurrent && playerState.playing
                var showQueueChoice by remember { mutableStateOf(false) }
                val buildTrack = {
                    SongPlaybackController.Track(
                        songId = currentSong.id,
                        title = currentSong.title,
                        artist = currentSong.artist,
                        // imageUrl 是官网镜像的相对路径口径，UI 侧经 CoverFrame
                        // 候选链加载（与列表/详情页封面同源同款回退）。
                        imageUrl = currentSong.imageUrl,
                        genre = currentSong.genre,
                        coverCandidates = CoverSources.candidates(currentSong.id, currentSong.imageUrl),
                        audioUrl = SongPlaybackController.audioUrlFor(currentSong.id),
                    )
                }
                if (!isVirtual) {
                Card(
                    modifier = (Modifier.fillMaxWidth()),
                    onClick = {
                        // 会话进行中且点的是另一首：让用户选「立即切换」还是「加入列表」
                        val active = playerState.track
                        if (active != null && active.songId != currentSong.id && playerState.prepared) {
                            showQueueChoice = true
                        } else {
                            SongPlaybackController.play(context, buildTrack())
                            onOpenPlayer()
                        }
                    },
                    pressFeedbackType = PressFeedbackType.Sink,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = if (isPlayingThis) MiuixIcons.Pause else MiuixIcons.Play,
                            contentDescription = if (isPlayingThis) "正在播放" else "播放乐曲",
                            tint = com.kira.kiba.ui.common.kibaIconTint(com.kira.kiba.ui.common.KibaIconTint.GREEN),
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isPlayingThis) "正在播放本曲" else "播放乐曲",
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "整轨试听 · 音源来自落雪",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
                } // !isVirtual：超前曲隐藏播放入口

                // 会话进行中点其他曲：「立即切换 / 加入列表」选择弹层
                KibaGlassDialog(
                    show = showQueueChoice,
                    title = "正在播放中",
                    summary = "《${playerState.track?.title ?: ""}》正在播放，要怎么播放《${currentSong.title}》？",
                    onDismissRequest = { showQueueChoice = false },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(text = "加入列表", onClick = {
                            SongPlaybackController.queueTrack(context, buildTrack())
                            Toast.makeText(
                                context,
                                "已加入播放列表，当前曲播完后播放",
                                Toast.LENGTH_SHORT,
                            ).show()
                            showQueueChoice = false
                        })
                        Spacer(Modifier.width(12.dp))
                        TextButton(text = "立即播放", onClick = {
                            SongPlaybackController.play(context, buildTrack())
                            onOpenPlayer()
                            showQueueChoice = false
                        })
                    }
                }

                // ── 加入歌单（「听」页我的歌单的挑歌入口）──
                Spacer(Modifier.height(8.dp))
                val playlistScope = rememberCoroutineScope()
                var showAddPlaylist by remember { mutableStateOf(false) }
                var playlists by remember { mutableStateOf<List<com.kira.kiba.core.db.entity.PlaylistEntity>>(emptyList()) }
                LaunchedEffect(showAddPlaylist) {
                    if (showAddPlaylist) {
                        playlists = withContext(Dispatchers.IO) {
                            AppDataBase.getInstance().playlistDao().observeAll().firstOrNull().orEmpty()
                        }
                    }
                }
                Card(
                    modifier = (Modifier.fillMaxWidth()),
                    onClick = { showAddPlaylist = true },
                    pressFeedbackType = PressFeedbackType.Sink,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = MiuixIcons.Add,
                            contentDescription = "加入歌单",
                            tint = com.kira.kiba.ui.common.kibaIconTint(com.kira.kiba.ui.common.KibaIconTint.PINK),
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "加入歌单",
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "收进「听」页我的歌单，整单连播",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }

                // 加入歌单弹层：列出全部歌单点选加入（无歌单时引导去「听」页创建）
                KibaGlassDialog(
                    show = showAddPlaylist,
                    title = "加入歌单",
                    summary = "把《${currentSong.title}》收进哪个歌单？",
                    onDismissRequest = { showAddPlaylist = false },
                ) {
                    Column {
                        if (playlists.isEmpty()) {
                            Text(
                                text = "还没有歌单\n去「听」页点「新建歌单」创建一个",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(12.dp))
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                                items(playlists.size) { index ->
                                    val pl = playlists[index]
                                    TextButton(
                                        text = pl.name,
                                        onClick = {
                                            playlistScope.launch {
                                                withContext(Dispatchers.IO) {
                                                    AppDataBase.getInstance().playlistDao()
                                                        .appendSong(pl.id, currentSong.id)
                                                }
                                                Toast.makeText(
                                                    context,
                                                    "已加入「${pl.name}」",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                                showAddPlaylist = false
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }

            // ── 别名 ──
            if (aliases.isNotEmpty()) {
                item(key = "alias_title") { SectionTitle("别名") }
                item(key = "alias") {
                    Card(modifier = (Modifier.fillMaxWidth())) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            aliases.forEach { alias ->
                                MetaChip(alias.alias)
                            }
                        }
                    }
                }
            }

            // ── 歌曲上线情况（dxrating 四服）──
            if (serverStatuses.isNotEmpty()) {
                item(key = "servers_title") { SectionTitle("歌曲上线情况") }
                item(key = "servers") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            serverStatuses.forEach { st ->
                                ServerStatusChip(status = st, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // ── 谱面 ──
            item(key = "charts_title") { SectionTitle("谱面（${charts.size}）· 点击查看详情") }
            for (chart in charts.sortedBy { it.difficultyType.ordinal }) {
                item(key = "chart_${chart.difficultyType.ordinal}") {
                    ChartCard(
                        chart = chart,
                        record = records.firstOrNull { it.levelIndex == chart.difficultyType.ordinal },
                        tagKind = dxMeta.chartTags[chart.difficultyType.ordinal]
                            ?: DxRatingInfo.TagKind.NONE,
                        onClick = { onOpenChart(currentSong.id, chart.difficultyType.ordinal) },
                    )
                }
            }

            item(key = "footer") {
                Text(
                    text = "数据来源：落雪曲库（lxns）· 水鱼曲库（diving-fish）· Dxrating Net",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * 单谱面卡（简略）：头部（难度 chip + 定数 + 旧定数变动）→ 谱师 footnote →
 * 构成 3×2 网格（InfoTile，与头部信息卡同一语言）→ 推分参考（Rating 档位 + BREAK 扣分线，弱化）→
 * 本地成绩（难度色容器归组强调）。点击进谱面详情。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartCard(
    chart: ChartEntity,
    record: RecordEntity?,
    tagKind: DxRatingInfo.TagKind = DxRatingInfo.TagKind.NONE,
    onClick: () -> Unit,
) {
    val diffColor = difficultyColor(chart.difficultyType)
    // 判定权重总分（上游 SongLevelFragment 口径，仅用于失分比例计算）
    val totalScore =
        (chart.notesTap + chart.notesTouch) + chart.notesHold * 2 +
            chart.notesSlide * 3 + chart.notesBreak * 5

    Card(
        modifier = (Modifier.fillMaxWidth()),
        onClick = onClick,
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // ── 头部（主重心）：难度 chip + 定数 + 旧定数变动 ──
            Row(verticalAlignment = Alignment.CenterVertically) {
                DifficultyChip(
                    text = "${difficultyLabel(chart.difficultyType)} ${chart.level}",
                    color = diffColor,
                )
                if (tagKind != DxRatingInfo.TagKind.NONE) {
                    Spacer(Modifier.width(6.dp))
                    AdvanceTagChip(tagKind.label)
                }
                HGap()
                Text(
                    text = "定数 ${chart.ds}",
                    style = MiuixTheme.textStyles.subtitle,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                chart.oldDs?.let { old ->
                    val (arrow, color) = when {
                        old < chart.ds -> "↑ 上调（原 $old）" to MiuixTheme.colorScheme.primary
                        old > chart.ds -> "↓ 下调（原 $old）" to MiuixTheme.colorScheme.onSurfaceVariantSummary
                        else -> "· 持平" to MiuixTheme.colorScheme.onSurfaceVariantSummary
                    }
                    Text(
                        text = arrow,
                        style = MiuixTheme.textStyles.footnote1,
                        color = color,
                    )
                }
            }
            // 谱师紧贴头部（次级，footnote 弱化），不再独立成组
            VGap(4.dp)
            Text(
                text = "谱师 ${chart.charter}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            VGap(12.dp)

            // ── 构成网格：3 列 × 2 行（与头部信息卡同一 InfoTile 语言）──
            // 分布数据驱动：正常曲（含在线更新快照的虚拟曲）显示真实构成；
            // assets 旧快照的虚拟曲无分布（入库时总物量堆在 TAP 位）→ 只显示总物量。
            val hasNoteDist = chart.notesHold > 0 || chart.notesSlide > 0 ||
                chart.notesTouch > 0 || chart.notesBreak > 0
            if (!hasNoteDist) {
                InfoTile("总物量", "${chart.notesTotal}", Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoTile("TAP", "${chart.notesTap}", Modifier.weight(1f))
                    InfoTile("HOLD", "${chart.notesHold}", Modifier.weight(1f))
                    InfoTile("SLIDE", "${chart.notesSlide}", Modifier.weight(1f))
                }
                VGap(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoTile("TOUCH", if (chart.notesTouch > 0) "${chart.notesTouch}" else "—", Modifier.weight(1f))
                    InfoTile("BREAK", "${chart.notesBreak}", Modifier.weight(1f))
                    InfoTile("总物量", "${chart.notesTotal}", Modifier.weight(1f))
                }
            }

            // ── 推分参考（三级信息，弱化为一组）──
            VGap(12.dp)
            Text(
                text = "推分参考 · 单曲 Rating",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            VGap(4.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RatingTierChip("SSS+", SongRating.maxSongRating(chart.ds))
                RatingTierChip("SSS", SongRating.songRating(chart.ds, 100.0))
                RatingTierChip("SS+", SongRating.songRating(chart.ds, 99.5))
                RatingTierChip("S+", SongRating.songRating(chart.ds, 98.0))
                RatingTierChip("S", SongRating.songRating(chart.ds, 97.0))
            }
            if (chart.notesBreak > 0) {
                // BREAK 扣分线（上游口径，与谱面详情页 BreakLossCard 同一套公式：
                // 50/100 落 = BREAK 保底/满判定的达成占比，大 G = 权重损失 + 加成修正）
                val fix = 0.01 / chart.notesBreak
                val loss50 = fix * 0.25
                val loss100 = fix * 0.5
                val breakGreat4x = 5.0 / totalScore * 0.2 + fix * 0.6
                VGap(4.dp)
                Text(
                    text = "BREAK 50 落 ≈ -${"%.4f".format(loss50 * 100)}%" +
                        "　100 落 ≈ -${"%.4f".format(loss100 * 100)}%" +
                        "　大 G ≈ -${"%.4f".format(breakGreat4x * 100)}%",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            // ── 本地成绩：难度色容器归组强调（若有成绩）──
            record?.let { r ->
                VGap(12.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(diffColor.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "%.4f%%".format(r.achievements),
                            style = MiuixTheme.textStyles.title1,
                            color = diffColor,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "本曲 Rating ${r.ra + r.apRatingBonus}",
                            style = MiuixTheme.textStyles.subtitle,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    VGap(6.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RankBadge(rate = r.rate.ifBlank { SongRating.rankOf(r.achievements) })
                        HGap(6.dp)
                        ComboBadge(fc = r.fc)
                        if (r.fs.isNotBlank()) HGap(6.dp)
                        SyncBadge(fs = r.fs)
                    }
                    VGap(4.dp)
                    Text(
                        text = "DX ${r.dxScore} / ${chart.notesTotal * 3}" +
                            "　单曲 Rating ${SongRating.songRating(chart.ds, r.achievements) + r.apRatingBonus}",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

/** Rating 档位小胶囊（档位名 + 该档位单曲 Rating）。 */
@Composable
private fun RatingTierChip(rank: String, rating: Int) {
    Box(
        modifier = Modifier
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = "$rank $rating",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.primary,
        )
    }
}

/** 信息网格单元：标签（次要色）在上、值（主色）在下，浅色圆角底，2×2 网格用。 */
@Composable
private fun InfoTile(label: String, value: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column {
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
                softWrap = true,
            )
        }
    }
}

/** 版本信息格：上方版本贴图（logo / NEW 徽章），下方标签 + 版本文字。 */
@Composable
private fun VersionTile(
    label: String,
    value: String,
    logoRes: Int,
    modifier: Modifier = Modifier,
    isNew: Boolean = false,
) {
    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column {
            // 贴图区：固定 40dp 高，等比缩放居中；无贴图时留白保持四格高度一致
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isNew) {
                    NewBadge()
                } else if (logoRes != 0) {
                    Image(
                        painter = painterResource(logoRes),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
                softWrap = true,
            )
        }
    }
}

/** maimaidata 风格 NEW 徽章：品红胶囊 + 白描边 + 白字。 */
@Composable
private fun NewBadge() {
    Box(
        modifier = Modifier
            .background(Color(0xFFF95792), RoundedCornerShape(999.dp))
            .border(1.5.dp, Color.White, RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 3.dp),
    ) {
        Text(
            text = "NEW",
            style = MiuixTheme.textStyles.body2,
            color = Color.White,
        )
    }
}

/** 歌曲上线情况：单个服务器状态格（服名 + 可游玩/不可游玩），四个等宽成一行。 */
@Composable
private fun ServerStatusChip(status: DxRatingInfo.ServerStatus, modifier: Modifier = Modifier) {
    val tint = if (status.available) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Column(
        modifier = modifier
            .background(
                if (status.available) tint.copy(alpha = 0.10f)
                else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                RoundedCornerShape(10.dp),
            )
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = status.label,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(tint, RoundedCornerShape(percent = 50)),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (status.available) "可游玩" else "不可游玩",
                style = MiuixTheme.textStyles.footnote2,
                color = tint,
            )
        }
    }
}

/** 小信息胶囊（流派 / BPM / notes 数等）。 */
@Composable
private fun MetaChip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** 超前/日限/非国服 tag：primary 着色，醒目但克制。 */
@Composable
private fun AdvanceTagChip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.primary,
        )
    }
}
