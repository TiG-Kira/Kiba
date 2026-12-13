package com.kira.kiba.ui.songdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.asFlow
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChuniChartEntity
import com.kira.kiba.core.db.entity.ChuniRecordEntity
import com.kira.kiba.core.db.entity.ChuniSongEntity
import com.kira.kiba.ui.common.ChuniDifficultyChip
import com.kira.kiba.ui.common.ChuniFcBadge
import com.kira.kiba.ui.common.ChuniInfoTile
import com.kira.kiba.ui.common.ChuniMetaChip
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.HGap
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.VGap
import com.kira.kiba.ui.common.chuniComboText
import com.kira.kiba.ui.common.chuniDifficultyAccent
import com.kira.kiba.ui.common.chuniDifficultyColor
import com.kira.kiba.ui.common.chuniDifficultyLabel
import com.kira.kiba.ui.common.chuniFcDisplay
import com.kira.kiba.ui.common.chuniRatingText
import com.kira.kiba.ui.common.chuniScoreText
import com.kira.kiba.ui.common.pageContentPadding
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * 中二节奏歌曲详情页（UI 版式对齐舞萌 [SongDetailScreen]，数据换中二节奏）。
 *
 * 内容：
 * - 信息卡：2×2 网格（BPM / 流派 / 版本 / 编号），与头部信息卡同一 InfoTile 语言；
 *   （中二无 SD/DX 区分、无 catcode、无 alias，故不做类型贴图与别名区）
 * - 各难度谱面卡（可点击进谱面详情）：头部（难度 chip + 定数 + 满连击）→ 谱师脚注 →
 *   notes 构成网格（仅落雪补齐时展示，复用头部 InfoTile 语言）→ 本地成绩（难度色容器归组；
 *   **只有打过的谱面才显示数值，未打过显示「暂未游玩」占位卡**）；
 * - 中二节奏不支持分享 / 播放，由 MainScreen 顶栏逻辑统一控制（详情顶栏不提供相应入口）。
 */
@Composable
fun ChuniSongDetailScreen(
    songId: Int,
    scrollBehavior: ScrollBehavior,
    onOpenChart: (songId: Int, difficultyOrdinal: Int) -> Unit,
) {
    val db = remember { AppDataBase.getInstance() }

    // 歌曲 + 谱面：一次性挂载加载（详情页粒度）
    val song by produceState<ChuniSongEntity?>(initialValue = null) {
        value = runCatching { db.chuniSongWithChartDao().getChuniSongById(songId) }.getOrNull()
    }
    val charts by produceState<List<ChuniChartEntity>>(initialValue = emptyList()) {
        value = runCatching { db.chuniSongWithChartDao().getChuniChartsBySongId(songId) }
            .getOrDefault(emptyList())
    }
    // 本地成绩：LiveData → Flow 响应式
    val records by remember(songId) {
        db.chuniSongWithChartDao().getChuniRecordsBySongId(songId).asFlow()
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
                    EmptyStateCard(
                        text = "歌曲加载中…\n若持续无数据，请先到「曲目页」同步中二节奏曲库",
                    )
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 信息卡：2×2 网格 BPM / 流派 / 版本 / 编号（与舞萌头部信息卡同一语言）──
            item(key = "tags") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChuniInfoTile("BPM", "${currentSong.bpm}", Modifier.weight(1f))
                            ChuniInfoTile("流派", currentSong.genre, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // 版本栏统一隐藏 "CHUNITHM" 字样：落雪 versions title 全带此前缀
                            // （CHUNITHM VERSE → VERSE）。仅展示层剥除，不污染库里的 from 原值
                            // （曲库页版本分组等仍用完整名）。去掉后为空（初代 "CHUNITHM"）时回退原值。
                            ChuniInfoTile(
                                "版本",
                                currentSong.from.removePrefix("CHUNITHM").trim()
                                    .ifEmpty { currentSong.from },
                                Modifier.weight(1f),
                            )
                            ChuniInfoTile("编号", "$songId", Modifier.weight(1f))
                        }
                    }
                }
            }

            // ── 谱面 ──
            item(key = "charts_title") { SectionTitle("谱面（${charts.size}）· 点击查看详情") }
            for (chart in charts.sortedBy { it.difficultyIndex }) {
                item(key = "chart_${chart.difficultyIndex}") {
                    ChuniChartCard(
                        chart = chart,
                        record = records.firstOrNull { it.levelIndex == chart.difficultyIndex },
                        onClick = { onOpenChart(currentSong.id, chart.difficultyIndex) },
                    )
                }
            }

            item(key = "footer") {
                Text(
                    text = "数据来源：落雪曲库（lxns）",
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
 * 单谱面卡（版式对齐舞萌 ChartCard）：头部（难度 chip + 定数 + 满连击构成）→
 * 谱师 footnote → notes 构成网格（落雪补齐时，InfoTile 语言）→
 * 本地成绩（难度色容器归组；未游玩给「暂未游玩」占位）。点击进谱面详情。
 *
 * 中二节奏无 BREAK 扣分 / Rating 档位表，故不展示舞萌的推分参考区。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChuniChartCard(
    chart: ChuniChartEntity,
    record: ChuniRecordEntity?,
    onClick: () -> Unit,
) {
    val accent = chuniDifficultyAccent(chart.difficultyIndex)
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // ── 头部（主重心）：难度 chip + 定数 + 满连击构成 ──
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChuniDifficultyChip(
                    text = "${chuniDifficultyLabel(chart.difficultyIndex)} ${chart.level}",
                    color = chuniDifficultyColor(chart.difficultyIndex),
                )
                HGap()
                Text(
                    text = if (chart.ds > 0.0) "定数 %.1f".format(chart.ds) else "定数 -",
                    style = MiuixTheme.textStyles.subtitle,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${chuniComboText(chart.combo)} 物量",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            // 谱师紧贴头部（次级，footnote 弱化），不再独立成组
            VGap(4.dp)
            Text(
                text = "谱师 ${chart.charter}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

            // ── 构成网格：落雪 lxns 补齐才有，3 列 × 2 行（与头部信息卡同一 InfoTile 语言）──
            if (chart.hasNotesBreakdown) {
                VGap(12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChuniInfoTile("TAP", "${chart.notesTap}", Modifier.weight(1f))
                    ChuniInfoTile("HOLD", "${chart.notesHold}", Modifier.weight(1f))
                    ChuniInfoTile("SLIDE", "${chart.notesSlide}", Modifier.weight(1f))
                }
                VGap(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChuniInfoTile("AIR", "${chart.notesAir}", Modifier.weight(1f))
                    ChuniInfoTile("FLICK", "${chart.notesFlick}", Modifier.weight(1f))
                    ChuniInfoTile("合计", "${chart.notesTap + chart.notesHold + chart.notesSlide + chart.notesAir + chart.notesFlick}", Modifier.weight(1f))
                }
            }

            // ── 本地成绩：难度色容器归组强调（若有成绩）；未游玩给占位 ──
            VGap(12.dp)
            if (record != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = chuniScoreText(record.score),
                            style = MiuixTheme.textStyles.title1,
                            color = accent,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "Rating ${chuniRatingText(record.ra)}",
                            style = MiuixTheme.textStyles.subtitle,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    VGap(6.dp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        chuniFcDisplay(record.fc)?.let { ChuniFcBadge(it) }
                        if (chart.ds > 0.0) {
                            ChuniMetaChip("定数 %.1f".format(chart.ds))
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MiuixTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                            RoundedCornerShape(10.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "暂未游玩",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}
