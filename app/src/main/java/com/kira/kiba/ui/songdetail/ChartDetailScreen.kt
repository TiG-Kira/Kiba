package com.kira.kiba.ui.songdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.KibaStatRow
import com.kira.kiba.ui.common.KibaStatTile
import com.kira.kiba.ui.theme.KibaShapes
import com.kira.kiba.ui.theme.KibaType
import com.kira.kiba.ui.theme.kibaHairlineColor
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.asFlow
import kotlinx.coroutines.flow.flowOf
import com.kira.kiba.core.data.DxRatingInfo
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChartEntity
import com.kira.kiba.core.db.entity.ChartStatsEntity
import com.kira.kiba.core.db.entity.RecordEntity
import com.kira.kiba.core.db.entity.SongDataEntity
import com.kira.kiba.core.stats.RelativeDifficulty
import com.kira.kiba.core.stats.SongRating
import com.kira.kiba.core.stats.statsLevelIndex
import com.kira.kiba.ui.common.DifficultyChip
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.HGap
import com.kira.kiba.core.host.AppExtensions
import com.kira.kiba.core.host.AppExtensions.ExtChartDetail
import com.kira.kiba.core.host.AppExtensions.ExtChartOrigin
import com.kira.kiba.ui.common.ChartDetailExtActions
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.RankBadge
import com.kira.kiba.ui.common.ComboBadge
import com.kira.kiba.ui.common.SyncBadge
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.difficultyLabel
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.material.KibaGlassBottomSheet
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 谱面详情页（对标 MaimaiData SongLevelFragment 的完整版）。
 *
 * 内容：
 * - 谱面头：难度 / 定数（旧定数对比）/ 谱师 / 歌曲名；
 * - 落雪谱面预览入口（App 内 WebView 加载落雪官方谱面确认播放页）；
 * - notes 构成与判定权重；
 * - **失分表**：Tap / Hold / Slide / Touch 四类 × Perfect(50/100 落) / Great / Good / Miss，
 *   BREAK 单独成表（含 4x / 3x / 2.5x 大 G 分档与 50/100 落保底），
 *   公式与上游 SongLevelFragment 完全一致；
 * - 单曲 Rating 档位表（SSS+ ~ D，公式：round(定数 × 完成度 × 乘数)）；
 * - 本地成绩（达成率 / 单曲 Rating / ra / DX 分 / FC / FS）。
 */
@Composable
fun ChartDetailScreen(
    songId: Int,
    difficultyOrdinal: Int,
    scrollBehavior: ScrollBehavior,
    onOpenPreview: (url: String, title: String, subtitle: String, songId: Int, imageUrl: String) -> Unit =
        { _, _, _, _, _ -> },
) {
    val db = remember { AppDataBase.getInstance() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var showMore by remember { mutableStateOf(false) }

    val song by produceState<SongDataEntity?>(initialValue = null) {
        value = runCatching { db.songDao().getAllSongsList().firstOrNull { it.id == songId } }
            .getOrNull()
    }
    val chart by produceState<ChartEntity?>(initialValue = null) {
        value = runCatching {
            db.chartDao().getChartsBySongId(songId)
                .firstOrNull { it.difficultyType.ordinal == difficultyOrdinal }
        }.getOrNull()
    }
    val records by remember(songId) {
        db.recordDao().getRecordsBySongId(songId).asFlow()
    }.collectAsState(initial = emptyList())

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val currentChart = chart

        // 拟合定数（水鱼 chart_stats）：相对难度数据源；未同步时为 null → 显示「暂时缺少数据」
        val chartStats by remember(currentChart) {
            val idx = currentChart?.difficultyType?.statsLevelIndex() ?: -1
            if (idx < 0) {
                flowOf<ChartStatsEntity?>(null)
            } else {
                db.chartStatsDao()
                    .getChartStatsBySongIdAndDifficultyIndex(songId, idx)
                    .asFlow()
            }
        }.collectAsState(initial = null)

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

        // dxrating 谱面配置 tag（Composable 作用域，LazyColumn content builder 外）
        val chartInfo by produceState(
            initialValue = DxRatingInfo.ChartInfo(false, emptyList(), null),
            key1 = currentChart.songId,
            key2 = currentChart.difficultyType,
        ) {
            // producer 抛未捕获异常会让 LaunchedEffect 崩溃 App，这里兜底
            value = runCatching {
                DxRatingInfo.chartInfo(context, currentChart.songId, currentChart.difficultyType)
            }.getOrDefault(DxRatingInfo.ChartInfo(false, emptyList(), null))
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 谱面头 ──
            item(key = "head") {
                ChartHeaderCard(chart = currentChart, song = song, fitDiff = chartStats?.fitDiff)
            }

            // ── 落雪谱面预览入口（App 内 WebView，加载失败可回退浏览器）──
            // 超前曲（虚拟曲）国服无谱面预览，隐藏入口。
            if (songId < DxRatingInfo.VIRTUAL_ID_BASE) {
            item(key = "preview") {
                KibaPanel {
                    ArrowPreference(
                        title = "谱面预览",
                        summary = "落雪官方谱面确认页，随音乐查看物量分布",
                        startAction = { PrefIcon(MiuixIcons.Play, com.kira.kiba.ui.common.KibaIconTint.GREEN) },
                        onClick = {
                            onOpenPreview(
                                chartPreviewUrl(currentChart),
                                song?.title ?: "未知曲目",
                                difficultyLabel(currentChart.difficultyType),
                                songId,
                                song?.imageUrl ?: "",
                            )
                        },
                    )
                }
            }
            } // 超前曲隐藏谱面预览

            // ── 插件动作区（谱面预览之后；无插件注册动作时不渲染）──
            if (AppExtensions.chartDetailActions(ExtChartOrigin.OFFICIAL).isNotEmpty()) {
                item(key = "ext_actions") {
                    ChartDetailExtActions(origin = ExtChartOrigin.OFFICIAL) {
                        ExtChartDetail(
                            origin = ExtChartOrigin.OFFICIAL,
                            songId = songId,
                            levelIndex = difficultyOrdinal,
                            chartKey = "",
                            title = song?.title ?: "",
                            artist = song?.artist ?: "",
                            level = currentChart.level,
                            ds = currentChart.ds,
                        )
                    }
                }
            }

            // ── 我的成绩（紧跟谱面信息，谱面构成之前）──
            val record = records.firstOrNull { it.levelIndex == difficultyOrdinal }
            record?.let { r ->
                item(key = "record_title") { SectionTitle("我的成绩") }
                item(key = "record") { RecordCard(chart = currentChart, record = r) }
            }

            // ── notes 构成 ──
            item(key = "notes_title") { SectionTitle("谱面构成") }
            item(key = "notes") { NotesCard(chart = currentChart) }

            // ── dxrating 谱面配置 tag ──
            if (chartInfo.tags.isNotEmpty()) {
                item(key = "dx_tag_title") { SectionTitle("谱面配置（DXRating）") }
                item(key = "dx_tag") { DxTagCard(tags = chartInfo.tags, url = chartInfo.chartUrl) }
            }

            // ── 更多信息（抽屉：失分表 / BREAK / 单曲 Rating）──
            item(key = "more") {
                KibaPanel {
                    ArrowPreference(
                        title = "更多信息",
                        summary = "判定失分表、BREAK 判定表、单曲 Rating 档位",
                        startAction = { PrefIcon(MiuixIcons.Info, com.kira.kiba.ui.common.KibaIconTint.BLUE) },
                        onClick = { showMore = true },
                    )
                }
            }
        }

        // ── 更多信息抽屉（柔光玻璃+ / 液态玻璃：玻璃抽屉；否则原生抽屉）──
        KibaGlassBottomSheet(
            show = showMore,
            title = "更多信息",
            onDismissRequest = { showMore = false },
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SectionTitle("判定失分表", trailing = "Perfect / Great / Good / Miss")
                LossTableCard(chart = currentChart)
                if (currentChart.notesBreak > 0) {
                    SectionTitle("BREAK 判定表")
                    BreakLossCard(chart = currentChart)
                }
                SectionTitle("单曲 Rating", trailing = "定数 × 完成度 × 乘数")
                RatingTableCard(chart = currentChart)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * 落雪谱面预览页 URL。
 *
 * chart_id = 曲目 id 原样（落雪 CDN 的 simai 谱面文件一曲一份、内含全部难度，
 * 不做 DX +10000 偏移；宴谱曲目 id ≥ 100000 亦原样）。
 * difficulty = 0..4（BASIC..Re:MASTER，与本地 level_index 同口径；
 * 落雪页面内部会 +2 映射到其 1=EASY~6=Re:MASTER 枚举）；
 * 宴谱省略，由落雪页面自行选择。
 */
fun chartPreviewUrl(chart: ChartEntity): String = buildString {
    append("https://maimai.lxns.net/chart?chart_id=")
    append(chart.songId)
    if (chart.difficultyType.ordinal <= 4) {
        append("&difficulty=")
        append(chart.difficultyType.ordinal)
    }
}

/** 谱面详情页 ArrowPreference 的左侧功能图标（彩色语义色，色板见 [com.kira.kiba.ui.common.KibaIconTint]）。 */
@Composable
private fun PrefIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: com.kira.kiba.ui.common.KibaIconTint,
) {
    top.yukonga.miuix.kmp.basic.Icon(
        imageVector = icon,
        contentDescription = null,
        tint = com.kira.kiba.ui.common.kibaIconTint(tint),
        modifier = Modifier.padding(end = 0.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartHeaderCard(chart: ChartEntity, song: SongDataEntity?, fitDiff: Double? = null) {
    val diffColor = difficultyColor(chart.difficultyType)
    // 难度色做底：本页的「身份」就是这一张谱面，颜色直接沿用游戏里的难度色，
    // 不做二次设计（绿/黄/红/紫/白 = BASIC..Re:MASTER 的既有语义）。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KibaShapes.hero)
            .background(
                Brush.linearGradient(
                    listOf(diffColor.copy(alpha = 0.20f), diffColor.copy(alpha = 0.03f)),
                ),
            )
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            // 左侧定数：整页唯一的"大数字"，字号比歌名大一档，视线先落在这里
            Column(modifier = Modifier.width(96.dp)) {
                Text(
                    text = "定数",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "${chart.ds}",
                    style = KibaType.display.copy(fontSize = 36.sp, lineHeight = 40.sp),
                    color = diffColor,
                )
                chart.oldDs?.let { old ->
                    Text(
                        text = when {
                            old < chart.ds -> "原 $old ↑"
                            old > chart.ds -> "原 $old ↓"
                            else -> "原 $old"
                        },
                        style = KibaType.caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                DifficultyChip(
                    text = "${difficultyLabel(chart.difficultyType)} ${chart.level}",
                    color = diffColor,
                )
                Spacer(Modifier.height(8.dp))
                song?.let {
                    Text(
                        text = it.title,
                        style = KibaType.rowTitle.copy(fontSize = 17.sp, lineHeight = 23.sp),
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = it.artist,
                        style = KibaType.caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
            LabeledValue(
                label = "相对难度",
                value = RelativeDifficulty.display(chart.ds, fitDiff),
                modifier = Modifier.weight(1f),
            )
            LabeledValue(
                label = "谱师",
                value = chart.charter.ifBlank { "—" },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 主视觉底部的小字段：标签在上、值在下（值超宽省略）。 */
@Composable
private fun LabeledValue(label: String, value: String, modifier: Modifier = Modifier) {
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
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotesCard(chart: ChartEntity) {
    val totalScore = totalScoreOf(chart)
    // 分布数据驱动：正常曲（含在线更新快照的虚拟曲）显示真实构成；
    // assets 旧快照的虚拟曲无分布（入库时总物量堆在 TAP 位）→ 只显示总物量。
    val hasDistribution = chart.notesHold > 0 || chart.notesSlide > 0 ||
        chart.notesTouch > 0 || chart.notesBreak > 0
    // note 构成用**堆叠条 + 图例**代替原来的两列表格：一屏就能看出这张谱是
    // 触手多、滑条多还是 BREAK 多，比逐行读数字快得多。
    val parts = buildList {
        add(NotePart("TAP", chart.notesTap, NoteTapColor))
        add(NotePart("HOLD", chart.notesHold, NoteHoldColor))
        add(NotePart("SLIDE", chart.notesSlide, NoteSlideColor))
        if (chart.notesTouch > 0) add(NotePart("TOUCH", chart.notesTouch, NoteTouchColor))
        add(NotePart("BREAK", chart.notesBreak, NoteBreakColor))
    }
    val total = parts.sumOf { it.count }.coerceAtLeast(1)

    KibaPanel {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "${chart.notesTotal}",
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
            if (hasDistribution) {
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
                    parts.forEach { part ->
                        NoteLegend(part)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "判定权重总分 $totalScore（TAP/TOUCH×1 + HOLD×2 + SLIDE×3 + BREAK×5）",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

private data class NotePart(val label: String, val count: Int, val color: Color)

/** note 构成色（数据可视化用色，与游戏内难度色无关，避免和谱面身份色混淆）。 */
private val NoteTapColor = Color(0xFF4C8DFF)
private val NoteHoldColor = Color(0xFF3FBF7F)
private val NoteSlideColor = Color(0xFFF2A93B)
private val NoteTouchColor = Color(0xFFB27CF0)
private val NoteBreakColor = Color(0xFFE8547E)

/** 图例：色块 + 类型 + 数量。 */
@Composable
private fun NoteLegend(part: NotePart) {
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

/**
 * 普通 note 失分表：Perfect 无失分；Great = 权重/总分×0.2；Good = ×0.5；Miss = 全额。
 */
@Composable
private fun LossTableCard(chart: ChartEntity) {
    val ts = totalScoreOf(chart).toDouble()
    val rows = listOf(
        LossRow("TAP", chart.notesTap, 1.0, ts),
        LossRow("HOLD", chart.notesHold, 2.0, ts),
        LossRow("SLIDE", chart.notesSlide, 3.0, ts),
        LossRow("TOUCH", chart.notesTouch, 1.0, ts),
    )
    KibaPanel {
        Column(modifier = Modifier.padding(16.dp)) {
            LossTableHeader()
            rows.forEach { row ->
                Spacer(Modifier.height(7.dp))
                LossTableRow(
                    label = row.label,
                    count = row.count,
                    perfect = "0",
                    great = pct(row.weight / ts * 0.2),
                    good = pct(row.weight / ts * 0.5),
                    miss = pct(row.weight / ts),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "单位：达成率失分百分比。Perfect（50/100 落）无失分。",
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * BREAK 判定表（上游口径）：
 * - 50 落 = 0.01/nb×0.25、100 落 = 0.01/nb×0.5（该 BREAK 仍保有的达成占比）
 * - 大 G 分档：4x = 5/ts×0.2 + 0.01/nb×0.6；3x = 5/ts×0.4 + …；2.5x = 5/ts×0.5 + …
 * - Good = 5/ts×0.6 + 0.01/nb×0.7；Miss = 5/ts + 0.01/nb
 */
@Composable
private fun BreakLossCard(chart: ChartEntity) {
    val ts = totalScoreOf(chart).toDouble()
    val nb = chart.notesBreak.toDouble()
    val fix = 0.01 / nb
    KibaPanel {
        Column(modifier = Modifier.padding(16.dp)) {
            LossRowLine(
                label = "50 落",
                value = pct(fix * 0.25),
                hint = "该 BREAK 保底达成占比",
            )
            LossRowLine(
                label = "100 落",
                value = pct(fix * 0.5),
                hint = "Perfect 满分达成占比",
            )
            LossRowLine(
                label = "大 G（4x / 3x / 2.5x）",
                value = "${pct(5.0 / ts * 0.2 + fix * 0.6)} / ${pct(5.0 / ts * 0.4 + fix * 0.6)} / ${pct(5.0 / ts * 0.5 + fix * 0.6)}",
                hint = "Great 三档",
            )
            LossRowLine(
                label = "Good",
                value = pct(5.0 / ts * 0.6 + fix * 0.7),
                hint = "",
            )
            LossRowLine(
                label = "Miss（断）",
                value = pct(5.0 / ts + fix),
                hint = "断 1 个 BREAK 的失分",
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "BREAK 满判定额外给 1% 达成加成（0.01/n），断掉则加成与权重一并损失。",
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 单曲 Rating 档位表：各档完成度下的单曲 Rating。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RatingTableCard(chart: ChartEntity) {
    val ds = chart.ds
    val tiers = listOf(
        "SSS+" to 100.5, "SSS" to 100.0, "SS+" to 99.5, "SS" to 99.0,
        "S+" to 98.0, "S" to 97.0, "AAA" to 94.0, "AA" to 90.0,
        "A" to 80.0, "BBB" to 75.0, "BB" to 70.0, "B" to 60.0,
        "C" to 50.0, "D" to 40.0,
    )
    val rows = tiers.map { (rank, achievement) ->
        listOf(rank, "${"%.1f".format(achievement)}%", "${SongRating.songRating(ds, achievement)}")
    }
    KibaPanel {
        Column(modifier = Modifier.padding(16.dp)) {
            SimpleTable(
                headers = listOf("档位", "达成率", "单曲 Rating"),
                weights = listOf(1f, 1f, 1.2f),
                rows = rows,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Rating = round(定数 × 完成度 × 乘数)，完成度封顶 100.5%（SSS+）。",
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = "注：实际成绩达 AP / AP+ 时，单曲 Rating 在此档位基础上再 +1 分。",
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun RecordCard(chart: ChartEntity, record: RecordEntity) {
    val diffColor = difficultyColor(chart.difficultyType)
    val maxDx = chart.notesTotal * 3
    KibaPanel {
        Column(modifier = Modifier.padding(16.dp)) {
            // 小屏 / 大字号自适应：把本行可用宽度折算成 sp 后与设计预算比对，
            // 不足时整行等比收缩。
            // 收缩系数作用于字号与贴图高度，官方徽章不会被 Row 挤到只剩一小块。
            val density = LocalDensity.current
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val contentWidthSp = with(density) { maxWidth.toSp().value }
                // 385sp：达成率文本 + 评级/连击/同步贴图一行的实测设计预算（320dp 窄屏实测校准）
                val scale = (contentWidthSp / 385f).coerceIn(0.55f, 1f)
                Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "%.4f%%".format(record.achievements),
                            style = KibaType.display.copy(
                                fontSize = (34 * scale).sp,
                                lineHeight = (38 * scale).sp,
                            ),
                            color = diffColor,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "达成率",
                            style = KibaType.caption,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        // 评级 / 连击 / 同步：官方贴图，原样使用（尺寸随行宽等比收缩）
                        RankBadge(
                            rate = record.rate.ifBlank { SongRating.rankOf(record.achievements) },
                            height = (34 * scale).dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        ComboBadge(fc = record.fc, height = (26 * scale).dp)
                        if (record.fs.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            SyncBadge(fs = record.fs, height = (26 * scale).dp)
                        }
                    }
                }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "DX 分数",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${record.dxScore} / $maxDx",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(6.dp))
            MiniBar(
                progress = if (maxDx > 0) record.dxScore.toFloat() / maxDx else 0f,
                color = diffColor,
            )
            Spacer(Modifier.height(14.dp))
            KibaStatRow {
                KibaStatTile(
                    label = "单曲 Rating",
                    value = "${SongRating.songRating(chart.ds, record.achievements) + record.apRatingBonus}",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                KibaStatTile(
                    label = "本曲 ra",
                    value = "${record.ra + record.apRatingBonus}",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    accent = diffColor,
                )
            }
        }
    }
}

/** 细进度条：用于 DX 分数这类「占满比」展示。 */
@Composable
private fun MiniBar(progress: Float, color: Color) {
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

// ── 表格基础组件 ──

/**
 * 轻量键值表格：表头（眉标色）+ 数据行（首列正文色，其余降一档），按 weight 分列。
 */
@Composable
private fun SimpleTable(
    headers: List<String>,
    weights: List<Float>,
    rows: List<List<String>>,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            headers.forEachIndexed { i, h ->
                Text(
                    text = h,
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(weights[i]),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEachIndexed { i, cell ->
                    Text(
                        text = cell,
                        style = KibaType.rowMeta,
                        color = if (i == 0) {
                            MiuixTheme.colorScheme.onSurface
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        modifier = Modifier.weight(weights[i]),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

private data class LossRow(val label: String, val count: Int, val weight: Double, val totalScore: Double)

/** 判定权重总分：TAP/TOUCH×1 + HOLD×2 + SLIDE×3 + BREAK×5（上游口径）。 */
private fun totalScoreOf(chart: ChartEntity): Int =
    (chart.notesTap + chart.notesTouch) + chart.notesHold * 2 +
        chart.notesSlide * 3 + chart.notesBreak * 5

/** 百分比格式化（4 位小数）。 */
private fun pct(value: Double): String = "%.4f%%".format(value * 100)

@Composable
private fun LossTableHeader() {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "类型",
            style = KibaType.caption,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(52.dp),
        )
        listOf("Perfect", "Great", "Good", "Miss").forEach { head ->
            Text(
                text = head,
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun LossTableRow(
    label: String,
    count: Int,
    perfect: String,
    great: String,
    good: String,
    miss: String,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.width(52.dp)) {
            Text(
                text = label,
                style = KibaType.rowMeta.copy(fontWeight = FontWeight.Medium),
                color = MiuixTheme.colorScheme.onSurface,
            )
            if (count > 0) {
                Text(
                    text = "×$count",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        CellText(perfect, MiuixTheme.colorScheme.onSurfaceVariantSummary)
        CellText(great, MiuixTheme.colorScheme.onSurface)
        CellText(good, MiuixTheme.colorScheme.onSurface)
        CellText(miss, MiuixTheme.colorScheme.primary)
    }
}

@Composable
private fun RowScope.CellText(value: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = value,
        style = KibaType.caption.copy(fontFeatureSettings = "tnum"),
        color = color,
        modifier = Modifier.weight(1f),
        textAlign = TextAlign.End,
    )
}

@Composable
private fun LossRowLine(label: String, value: String, hint: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = KibaType.rowMeta.copy(fontWeight = FontWeight.Medium),
            color = MiuixTheme.colorScheme.onSurface,
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = value,
                style = KibaType.rowMeta.copy(fontFeatureSettings = "tnum"),
                color = MiuixTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
            )
            if (hint.isNotBlank()) {
                Text(
                    text = hint,
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/**
 * dxrating 谱面配置 tag 卡片：每个 tag 一枚胶囊，整卡可点击跳 dxrating 谱面页查看详情。
 * tag 来自 dxrating 社区标注（错位 / 散打 / 诈称谱…），描述谱面包含的配置/难度/评价。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DxTagCard(tags: List<String>, url: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    KibaPanel(
        // url 为空时整卡不可点击
        onClick = url?.let { u -> { com.kira.kiba.core.utils.BrowserJump.openUrl(context, u) } },
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(KibaShapes.chip)
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = tag,
                            style = KibaType.caption,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (url != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "数据来源 DXRating · 点击查看谱面详情",
                    style = KibaType.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
