package com.kira.kiba.ui.songdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.kira.kiba.ui.common.VGap
import com.kira.kiba.ui.common.RankBadge
import com.kira.kiba.ui.common.ComboBadge
import com.kira.kiba.ui.common.SyncBadge
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.difficultyLabel
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.material.KibaGlassBottomSheet
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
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
            item(key = "preview") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "谱面预览（落雪）",
                        summary = "加载落雪官方谱面确认播放页，可随音乐查看每拍物量分布",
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
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "更多信息",
                        summary = "判定失分表 · BREAK 判定表 · 单曲 Rating 档位",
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
                SectionTitle("判定失分表（Perfect / Great / Good / Miss）")
                LossTableCard(chart = currentChart)
                if (currentChart.notesBreak > 0) {
                    SectionTitle("BREAK 判定表")
                    BreakLossCard(chart = currentChart)
                }
                SectionTitle("单曲 Rating（定数 × 完成度 × 乘数）")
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
    Card(modifier = (Modifier.fillMaxWidth())) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DifficultyChip(
                    text = "${difficultyLabel(chart.difficultyType)} ${chart.level}",
                    color = diffColor,
                )
                HGap()
                Text(
                    text = "定数 ${chart.ds}",
                    style = MiuixTheme.textStyles.title3,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                chart.oldDs?.let { old ->
                    val (arrow, color) = when {
                        old < chart.ds -> "↑ 上调" to MiuixTheme.colorScheme.primary
                        old > chart.ds -> "↓ 下调" to MiuixTheme.colorScheme.onSurfaceVariantSummary
                        else -> "· 持平" to MiuixTheme.colorScheme.onSurfaceVariantSummary
                    }
                    Text(
                        text = "$arrow（原 $old）",
                        style = MiuixTheme.textStyles.footnote1,
                        color = color,
                    )
                }
            }
            VGap(6.dp)
            song?.let {
                Text(
                    text = "${it.title}　${it.artist}",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                VGap(2.dp)
            }
            VGap(2.dp)
            Text(
                text = "相对难度：${RelativeDifficulty.display(chart.ds, fitDiff)}",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            VGap(2.dp)
            Text(
                text = "谱师：${chart.charter}",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotesCard(chart: ChartEntity) {
    val totalScore = totalScoreOf(chart)
    val rows = buildList {
        add(listOf("总", "${chart.notesTotal}"))
        add(listOf("TAP", "${chart.notesTap}"))
        add(listOf("HOLD", "${chart.notesHold}"))
        add(listOf("SLIDE", "${chart.notesSlide}"))
        if (chart.notesTouch > 0) add(listOf("TOUCH", "${chart.notesTouch}"))
        add(listOf("BREAK", "${chart.notesBreak}"))
    }
    Card(modifier = (Modifier.fillMaxWidth())) {
        Column(modifier = Modifier.padding(16.dp)) {
            SimpleTable(
                headers = listOf("Note 类型", "数量"),
                weights = listOf(1f, 1f),
                rows = rows,
            )
            VGap(8.dp)
            Text(
                text = "判定权重总分 $totalScore（TAP/TOUCH×1 + HOLD×2 + SLIDE×3 + BREAK×5）",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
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
    Card(modifier = (Modifier.fillMaxWidth())) {
        Column(modifier = Modifier.padding(16.dp)) {
            LossTableHeader()
            rows.forEach { row ->
                VGap(6.dp)
                LossTableRow(
                    label = row.label,
                    count = row.count,
                    perfect = "0",
                    great = pct(row.weight / ts * 0.2),
                    good = pct(row.weight / ts * 0.5),
                    miss = pct(row.weight / ts),
                )
            }
            VGap(8.dp)
            Text(
                text = "单位为达成率失分百分比；Perfect（50/100 落）无失分。",
                style = MiuixTheme.textStyles.footnote2,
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
    Card(modifier = (Modifier.fillMaxWidth())) {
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
            VGap(6.dp)
            Text(
                text = "BREAK 每个满判定额外给 1% 达成加成（0.01/n），断掉则该加成与权重一并损失。",
                style = MiuixTheme.textStyles.footnote2,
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
    Card(modifier = (Modifier.fillMaxWidth())) {
        Column(modifier = Modifier.padding(16.dp)) {
            SimpleTable(
                headers = listOf("档位", "达成率", "单曲 Rating"),
                weights = listOf(1f, 1f, 1.2f),
                rows = rows,
            )
            VGap(8.dp)
            Text(
                text = "Rating = round(定数 × 完成度 × 乘数)，完成度封顶 100.5%（SSS+）。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun RecordCard(chart: ChartEntity, record: RecordEntity) {
    val diffColor = difficultyColor(chart.difficultyType)
    Card(modifier = (Modifier.fillMaxWidth())) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "%.4f%%".format(record.achievements),
                    style = MiuixTheme.textStyles.title1,
                    color = diffColor,
                )
            }
            // 成绩的下一行：评级 / 连击 / 同步贴图 + 本曲 Rating
            VGap(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RankBadge(rate = record.rate.ifBlank { SongRating.rankOf(record.achievements) })
                HGap(6.dp)
                ComboBadge(fc = record.fc)
                if (record.fs.isNotBlank()) HGap(6.dp)
                SyncBadge(fs = record.fs)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "获得的本曲 Rating ${record.ra}",
                    style = MiuixTheme.textStyles.subtitle,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            VGap(4.dp)
            Text(
                text = "单曲 Rating ${SongRating.songRating(chart.ds, record.achievements)}" +
                    "　DX 分数 ${record.dxScore} / ${chart.notesTotal * 3}",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

// ── 表格基础组件 ──

/**
 * 轻量键值表格：表头（灰色 footnote）+ 数据行（正文色，按 weight 分列）。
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
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(weights[i]),
                )
            }
        }
        VGap(6.dp)
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEachIndexed { i, cell ->
                    Text(
                        text = cell,
                        style = MiuixTheme.textStyles.body2,
                        color = if (i == 0) {
                            MiuixTheme.colorScheme.onSurface
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        modifier = Modifier.weight(weights[i]),
                    )
                }
            }
            VGap(5.dp)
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
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(52.dp),
        )
        Text(
            text = "Perfect",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
        Text(
            text = "Great",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
        Text(
            text = "Good",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
        Text(
            text = "Miss",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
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
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
            )
            if (count > 0) {
                Text(
                    text = "×$count",
                    style = MiuixTheme.textStyles.footnote2,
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
        style = MiuixTheme.textStyles.footnote1,
        color = color,
        modifier = Modifier.weight(1f),
        textAlign = TextAlign.End,
    )
}

@Composable
private fun LossRowLine(label: String, value: String, hint: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = value,
                style = MiuixTheme.textStyles.subtitle,
                color = MiuixTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
            )
            if (hint.isNotBlank()) {
                Text(
                    text = hint,
                    style = MiuixTheme.textStyles.footnote2,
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        // miuix Card 的 onClick 重载无 enabled 参数：url 为空时传 null 即整卡不可点击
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
                            .background(
                                MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                                androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = tag,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (url != null) {
                VGap(8.dp)
                Text(
                    text = "数据来源 DXRating · 点击查看谱面详情",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
