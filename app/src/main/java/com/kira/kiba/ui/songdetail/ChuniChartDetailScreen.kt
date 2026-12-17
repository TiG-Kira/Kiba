package com.kira.kiba.ui.songdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.asFlow
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.stats.ChuniPushRecommender
import com.kira.kiba.core.db.entity.ChuniChartEntity
import com.kira.kiba.core.db.entity.ChuniRecordEntity
import com.kira.kiba.core.db.entity.ChuniSongEntity
import com.kira.kiba.ui.common.ChuniDifficultyChip
import com.kira.kiba.ui.common.ChuniFcBadge
import com.kira.kiba.ui.common.ChuniInfoTile
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.ColoredPrefIcon
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.KibaStatRow
import com.kira.kiba.ui.common.KibaStatTile
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.chuniComboText
import com.kira.kiba.ui.common.chuniDifficultyAccent
import com.kira.kiba.ui.common.chuniDifficultyColor
import com.kira.kiba.ui.common.chuniDifficultyLabel
import com.kira.kiba.ui.common.chuniFcDisplay
import com.kira.kiba.ui.common.chuniRatingText
import com.kira.kiba.ui.common.chuniScoreText
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.theme.KibaShapes
import com.kira.kiba.ui.theme.KibaType
import com.kira.kiba.ui.theme.kibaHairlineColor
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 中二节奏谱面详情页（UI 版式对齐舞萌 [ChartDetailScreen]，数据换中二节奏）。
 *
 * 内容：
 * - 谱面头 hero：难度色渐变底 + 大定数 + 难度 chip + 歌名/艺术家 + 发丝线 +
 *   「谱师 / 谱面满连击」LabeledValue（复用舞萌主视觉语言）；
 * - 我的成绩（若有）：分数（0–1010000）大字 + FC 徽章 + 分数进度条 + 双 stat tile；
 * - notes 构成：堆叠条 + 图例（落雪曲库自带物量细分），与舞萌 NotesCard 同一视觉；
 * - 谱面信息：InfoTile 网格。
 *
 * 注意：「谱面满连击」是谱面物量（所有人一样），不是玩家自己的连击 —— 中二体系不记录
 * 玩家单次连击；主源切落雪后谱面普遍带物量，个别谱面缺 combo 时显示「暂缺」而非 0。
 * 中二无 BREAK 扣分机制、无 Rating 档位表、不支持分享，故不展示舞萌对应区块。
 *
 * 落雪谱面预览入口：与舞萌同款 App 内 WebView（[ChartPreviewScreen]），URL 带
 * `game=chunithm` 让落雪加载中二播放器（chunithm-chart-engine），网页顶栏由
 * [injectKibaStyle] 统一隐藏（复用舞萌侧 JS，两游戏同页同构）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChuniChartDetailScreen(
    songId: Int,
    difficultyOrdinal: Int,
    scrollBehavior: ScrollBehavior,
    onOpenPreview: (url: String, title: String, subtitle: String, songId: Int, imageUrl: String) -> Unit,
) {
    val db = remember { AppDataBase.getInstance() }

    val song by produceState<ChuniSongEntity?>(initialValue = null) {
        value = runCatching { db.chuniSongWithChartDao().getChuniSongById(songId) }.getOrNull()
    }
    val chart by produceState<ChuniChartEntity?>(initialValue = null) {
        value = runCatching {
            db.chuniSongWithChartDao().getChuniChartsBySongId(songId)
                .firstOrNull { it.difficultyIndex == difficultyOrdinal }
        }.getOrNull()
    }
    val records by remember(songId) {
        db.chuniSongWithChartDao().getChuniRecordsBySongId(songId).asFlow()
    }.collectAsState(initial = emptyList())

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val currentChart = chart

        if (currentChart == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = pageContentPadding(withNavBar = false),
            ) {
                item { EmptyStateCard(text = "谱面加载中…") }
            }
            return@Scaffold
        }

        val accent = chuniDifficultyAccent(currentChart.difficultyIndex)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 谱面头 hero ──
            item(key = "head") {
                ChuniChartHeaderCard(chart = currentChart, song = song, accent = accent)
            }

            // ── 落雪谱面预览入口（App 内 WebView，加载失败可回退浏览器）──
            item(key = "preview") {
                KibaPanel {
                    ArrowPreference(
                        title = "谱面预览",
                        summary = "落雪官方谱面确认页，随音乐查看物量分布",
                        startAction = {
                            ColoredPrefIcon(
                                icon = MiuixIcons.Play,
                                tint = KibaIconTint.GREEN,
                            )
                        },
                        onClick = {
                            onOpenPreview(
                                chuniChartPreviewUrl(songId, difficultyOrdinal),
                                song?.title ?: "未知曲目",
                                chuniDifficultyLabel(difficultyOrdinal),
                                songId,
                                song?.imageUrl ?: "",
                            )
                        },
                    )
                }
            }

            // ── 我的成绩（紧跟谱面头）──
            val record = records.firstOrNull { it.levelIndex == difficultyOrdinal }
            if (record != null) {
                item(key = "record_title") { SectionTitle("我的成绩") }
                item(key = "record") { ChuniRecordCard(chart = currentChart, record = record, accent = accent) }
            }

            // ── notes 构成（落雪补齐才有）──
            if (currentChart.hasNotesBreakdown) {
                item(key = "notes_title") { SectionTitle("谱面构成") }
                item(key = "notes") { ChuniNotesCard(chart = currentChart) }
            }

            // ── 谱面信息 ──
            item(key = "info_title") { SectionTitle("谱面信息") }
            item(key = "info") {
                KibaPanel {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChuniInfoTile(
                                "定数",
                                if (currentChart.ds > 0.0) "%.1f".format(currentChart.ds) else "-",
                                Modifier.weight(1f),
                            )
                            ChuniInfoTile("等级", currentChart.level, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChuniInfoTile("谱师", currentChart.charter, Modifier.weight(1f))
                            ChuniInfoTile("谱面满连击", chuniComboText(currentChart.combo), Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 落雪中二谱面预览页 URL。
 *
 * 落雪 `/chart` 同页双游戏：`game=chunithm` 走 chunithm-chart-engine 播放器，
 * `chart_id` = 中二曲目 id（落雪库原样），`difficulty` = 0..4（BASIC..ULTIMA，
 * 与本地 difficultyIndex / level_index 同口径）；5 = WORLD'S END 页面自带难度按钮，
 * 这里也原样透传，落雪引擎无数据时自动落到可选难度。
 *
 * 网页顶栏隐藏、加载失败回退浏览器、后台播放均由 [ChartPreviewScreen] 统一负责。
 */
internal fun chuniChartPreviewUrl(songId: Int, difficultyOrdinal: Int): String =
    "https://maimai.lxns.net/chart?game=chunithm&chart_id=$songId&difficulty=$difficultyOrdinal"

/** 谱面头 hero：难度色渐变底 + 大定数 + 难度 chip + 歌名/艺术家 + 发丝线 + 谱师/物量。 */
@Composable
private fun ChuniChartHeaderCard(chart: ChuniChartEntity, song: ChuniSongEntity?, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KibaShapes.hero)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.03f)),
                ),
            )
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            // 左侧定数：整页唯一的"大数字"
            Column(modifier = Modifier.width(96.dp)) {
                Text(
                    text = "定数",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = if (chart.ds > 0.0) "%.1f".format(chart.ds) else "-",
                    style = KibaType.display.copy(fontSize = 36.sp, lineHeight = 40.sp),
                    color = accent,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                ChuniDifficultyChip(
                    text = "${chuniDifficultyLabel(chart.difficultyIndex)} ${chart.level}",
                    color = chuniDifficultyColor(chart.difficultyIndex),
                )
                Spacer(Modifier.height(8.dp))
                song?.let {
                    Text(
                        text = it.title,
                        style = KibaType.rowTitle.copy(fontSize = 17.sp, lineHeight = 23.sp),
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = it.artist,
                        style = KibaType.caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(kibaHairlineColor()),
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            ChuniLabeledValue(
                label = "谱师",
                value = chart.charter.ifBlank { "—" },
                modifier = Modifier.weight(1f),
            )
            ChuniLabeledValue(
                label = "谱面满连击",
                value = chuniComboText(chart.combo),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 主视觉底部的小字段：标签在上、值在下（值超宽省略）。 */
@Composable
private fun ChuniLabeledValue(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = KibaType.caption,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = value,
            style = KibaType.rowMeta,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 我的成绩：分数大字 + FC 徽章 + 分数进度条 + 双 stat tile（版式对齐舞萌 RecordCard）。 */
@Composable
private fun ChuniRecordCard(chart: ChuniChartEntity, record: ChuniRecordEntity, accent: Color) {
    val maxScore = ChuniPushRecommender.MAX_SCORE
    KibaPanel {
        Column(modifier = Modifier.padding(16.dp)) {
            // 小屏 / 大字号自适应：把本行可用宽度折算成 sp 后与设计预算比对，不足时等比收缩
            val density = LocalDensity.current
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val contentWidthSp = with(density) { maxWidth.toSp().value }
                val scale = (contentWidthSp / 385f).coerceIn(0.55f, 1f)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = chuniScoreText(record.score),
                        style = KibaType.display.copy(
                            fontSize = (34 * scale).sp,
                            lineHeight = (38 * scale).sp,
                        ),
                        color = accent,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "分数",
                        style = KibaType.caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    chuniFcDisplay(record.fc)?.let { ChuniFcBadge(it) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "分数进度",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${record.score} / $maxScore",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(6.dp))
            ChuniMiniBar(
                progress = if (maxScore > 0) record.score.toFloat() / maxScore else 0f,
                color = accent,
            )
            Spacer(Modifier.height(14.dp))
            KibaStatRow {
                KibaStatTile(
                    label = "本谱面 Rating",
                    value = chuniRatingText(record.ra),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                KibaStatTile(
                    label = "定数",
                    value = if (chart.ds > 0.0) "%.1f".format(chart.ds) else "-",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    accent = accent,
                )
            }
        }
    }
}

/** 细进度条：用于分数这类「占满比」展示。 */
@Composable
private fun ChuniMiniBar(progress: Float, color: Color) {
    val p = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(color.copy(alpha = 0.16f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(p)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
    }
}

/** notes 构成：堆叠条 + 图例（版式对齐舞萌 NotesCard，色板用中二专属）。 */
@Composable
private fun ChuniNotesCard(chart: ChuniChartEntity) {
    val parts = buildList {
        add(ChuniNotePart("TAP", chart.notesTap, NoteTapColor))
        add(ChuniNotePart("HOLD", chart.notesHold, NoteHoldColor))
        add(ChuniNotePart("SLIDE", chart.notesSlide, NoteSlideColor))
        add(ChuniNotePart("AIR", chart.notesAir, NoteAirColor))
        add(ChuniNotePart("FLICK", chart.notesFlick, NoteFlickColor))
    }
    val total = parts.sumOf { it.count }.coerceAtLeast(1)

    KibaPanel {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "$total",
                    style = KibaType.statValue.copy(fontSize = 24.sp, lineHeight = 28.sp),
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "个 note",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
            ) {
                parts.forEach { part ->
                    if (part.count > 0) {
                        Box(
                            modifier = Modifier
                                .weight(part.count.toFloat())
                                .fillMaxHeight()
                                .background(part.color),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                parts.forEach { ChuniNoteLegend(it) }
            }
        }
    }
}

private data class ChuniNotePart(val label: String, val count: Int, val color: Color)

/** notes 构成色（数据可视化用色，与难度身份色无关）。 */
private val NoteTapColor = Color(0xFF4C8DFF)
private val NoteHoldColor = Color(0xFF3FBF7F)
private val NoteSlideColor = Color(0xFFF2A93B)
private val NoteAirColor = Color(0xFFB27CF0)
private val NoteFlickColor = Color(0xFFE8547E)

@Composable
private fun ChuniNoteLegend(part: ChuniNotePart) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(part.color),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = part.label,
            style = KibaType.caption,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "${part.count}",
            style = KibaType.caption,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}
