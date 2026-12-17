package com.kira.kiba.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.model.CoursePassEstimator
import com.kira.kiba.core.network.LxnsCourseApi
import com.kira.kiba.ui.common.CourseRankBadge
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.KibaStatRow
import com.kira.kiba.ui.common.KibaStatTile
import com.kira.kiba.ui.common.KibaStatusPill
import com.kira.kiba.ui.common.KibaTextField
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.difficultyLabel
import com.kira.kiba.ui.common.kibaIconTint
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.theme.KibaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 段位查询页（落雪 courses 数据源；4.3.4 重设计为「数据看板」风格 + 通过率预估工具）。
 *
 * 两级选择：大类（category 数据驱动）→ 细分段位（落雪同源徽章素材）。
 * 选中后以 KPI 卡片展示血量/回复/伤害规则与曲目列表；曲目点击进本地曲库详情。
 * 新增「通过率预估」：输入每首曲的 GREAT/GOOD/MISS 数量，实时血量轨迹 +
 * 综合通关概率（血量主线 + 可解释的心理学调整项，仅供参考），真段位指出第几首被强制结束。
 *
 * 选择/输入状态存 [CourseQueryStateCache]——从曲目详情返回时不被重置。
 */
@Composable
fun CourseQueryScreen(
    scrollBehavior: ScrollBehavior,
    chunithm: Boolean,
    onOpenSong: (songId: Int, chuni: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()

    var courses by remember { mutableStateOf<List<LxnsCourseApi.Course>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    // 选择状态：从进程级缓存读回，操作写回（从详情返回不重置）
    var tab by remember { mutableStateOf(CourseQueryStateCache.tab) }
    var selectedId by remember { mutableStateOf<Long?>(CourseQueryStateCache.selectedId) }

    // 切游戏：缓存属于另一套数据，清空重来（避免 tab 对不上）
    LaunchedEffect(chunithm) {
        if (CourseQueryStateCache.lastChunithm != chunithm) {
            CourseQueryStateCache.reset()
            CourseQueryStateCache.lastChunithm = chunithm
            tab = ""
            selectedId = null
        }
    }

    val tabs = remember(courses) {
        val seen = LinkedHashSet<String>()
        courses.forEach { seen.add(it.category) }
        seen.toList()
    }

    fun load() {
        loading = true
        error = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { LxnsCourseApi.fetch(chunithm) } }
            loading = false
            result.onSuccess { list ->
                courses = list
                if (tab.isBlank() || tab !in list.map { it.category }) {
                    tab = list.firstOrNull()?.category.orEmpty()
                    CourseQueryStateCache.tab = tab
                }
            }.onFailure { error = it.message ?: "段位数据加载失败" }
        }
    }

    LaunchedEffect(chunithm) { load() }

    val tabCourses = remember(courses, tab) { courses.filter { it.category == tab } }
    val selected = remember(tabCourses, selectedId) { tabCourses.firstOrNull { it.id == selectedId } }
    val isShinTab = remember(chunithm, tabCourses) {
        !chunithm && tabCourses.any { it.courseRank in 11..23 }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "intro") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("段位认定 · 血量规则与通过率预估", style = MiuixTheme.textStyles.subtitle,
                            color = MiuixTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text("选择段位查看血量规则；可输入每首曲的判定数量预估通关概率。数据来源：落雪查分器。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }

            if (loading) {
                item(key = "loading") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text("正在加载段位数据…", style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp))
                    }
                }
            }

            if (error.isNotBlank()) {
                item(key = "error") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("段位数据加载失败", style = MiuixTheme.textStyles.subtitle,
                                color = MiuixTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(6.dp))
                            Text(error, style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            Spacer(Modifier.height(10.dp))
                            TextButton(text = "重试", onClick = { load() })
                        }
                    }
                }
            }

            if (!loading && error.isBlank() && courses.isNotEmpty()) {
                // ── 一级大类：胶囊 tab（横向可滚动）──
                item(key = "tabs") {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tabs.forEach { t ->
                            val active = t == tab
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(20.dp))
                                    .background(
                                        if (active) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                    )
                                    .clickable {
                                        tab = t
                                        CourseQueryStateCache.tab = t
                                        selectedId = null
                                        CourseQueryStateCache.selectedId = null
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(t, style = MiuixTheme.textStyles.body2,
                                    color = if (active) MiuixTheme.colorScheme.onPrimary
                                    else MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                        }
                    }
                }

                // ── 二级段位：徽章卡片横滑 ──
                item(key = "subtabs") {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        tabCourses.forEach { c ->
                            val active = c.id == selectedId
                            Column(
                                modifier = Modifier.clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (active) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                                    )
                                    .clickable {
                                        selectedId = c.id
                                        CourseQueryStateCache.selectedId = c.id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (c.courseRank > 0) {
                                    CourseRankBadge(rank = c.courseRank, name = c.name, width = 88.dp)
                                } else {
                                    Text(c.name, style = MiuixTheme.textStyles.body2,
                                        color = if (active) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.onSurface)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(c.name, style = MiuixTheme.textStyles.footnote2,
                                    color = if (active) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                        }
                    }
                }

                if (isShinTab) {
                    item(key = "shin_warning") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("⚠", style = MiuixTheme.textStyles.body1)
                                Spacer(Modifier.width(10.dp))
                                Text("$tab：血量一旦归零，本轮游戏会被立刻结束。",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                if (selected != null) {
                    // ── 段位规则 KPI 卡 ──
                    item(key = "detail") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selected.courseRank > 0) {
                                        CourseRankBadge(rank = selected.courseRank, name = selected.name, width = 132.dp)
                                    } else {
                                        Text(selected.name, style = MiuixTheme.textStyles.headline2,
                                            color = MiuixTheme.colorScheme.primary)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    KibaStatusPill(text = tab,
                                        color = kibaIconTint(KibaIconTint.PURPLE), filled = true)
                                }
                                Spacer(Modifier.height(12.dp))
                                KibaStatRow {
                                    KibaStatTile("初始血量", "${selected.life}",
                                        modifier = Modifier.weight(1f).fillMaxHeightCompat())
                                    KibaStatTile("下首回血", "+${selected.recover}",
                                        modifier = Modifier.weight(1f).fillMaxHeightCompat())
                                    KibaStatTile("曲目数", "${selected.songs.size}",
                                        modifier = Modifier.weight(1f).fillMaxHeightCompat())
                                }
                                val dmgText = selected.damage.entries(chunithm)
                                    .joinToString(" · ") { (k, v) -> "$k −$v" }
                                if (dmgText.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Text("判定扣血：$dmgText", style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                }
                            }
                        }
                    }

                    if (selected.songs.isNotEmpty()) {
                        item(key = "pass_tool") {
                            PassEstimateCard(course = selected, chunithm = chunithm,
                                isShin = selected.courseRank in 11..23)
                        }
                    }

                    // ── 曲目列表 ──
                    if (selected.songs.isNotEmpty()) {
                        item(key = "songs_title") { SectionTitle("曲目（${selected.songs.size} 首）") }
                        item(key = "songs") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    selected.songs.forEachIndexed { index, song ->
                                        val localId = if (!chunithm && song.type == "dx") song.id + 10000 else song.id
                                        Row(
                                            modifier = Modifier.fillMaxWidth()
                                                .clickable { onOpenSong(localId, chunithm) }.padding(vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("${index + 1}", style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = Modifier.width(24.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(song.title, style = MiuixTheme.textStyles.body1,
                                                    color = MiuixTheme.colorScheme.onSurface)
                                                Spacer(Modifier.height(2.dp))
                                                Text(difficultyLabel(song.difficulty),
                                                    style = MiuixTheme.textStyles.footnote2,
                                                    color = MiuixTheme.colorScheme.primary)
                                            }
                                            Text("›", style = MiuixTheme.textStyles.body1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (selected.pools.isNotEmpty()) {
                        selected.pools.forEachIndexed { poolIndex, pool ->
                            item(key = "pool_$poolIndex") { SectionTitle("候选组 ${poolIndex + 1}（${pool.size} 首）") }
                            item(key = "pool_cards_$poolIndex") {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                        pool.forEach { song ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth()
                                                    .clickable { onOpenSong(song.id, chunithm) }.padding(vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(song.title, style = MiuixTheme.textStyles.body1,
                                                        color = MiuixTheme.colorScheme.onSurface)
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(difficultyLabel(song.difficulty),
                                                        style = MiuixTheme.textStyles.footnote2,
                                                        color = MiuixTheme.colorScheme.primary)
                                                }
                                                Text("›", style = MiuixTheme.textStyles.body1,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (selected.levelRanges.isNotEmpty()) {
                        item(key = "ranges") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("随机段位：从符合以下定数范围的曲目中随机抽取（无固定曲目）。",
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(8.dp))
                                    selected.levelRanges.forEach { r ->
                                        val diffs = r.difficulties.joinToString(" / ") { difficultyLabel(it) }
                                        Text("$diffs　${r.minLevel} - ${r.maxLevel}",
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 让 KibaStatRow 子项等高填充。 */
@Composable
private fun Modifier.fillMaxHeightCompat(): Modifier = this.fillMaxHeight()

/**
 * 通过率预估卡：每首曲输入判定次数 → 实时血量轨迹 + 综合通关概率。
 * 判定项数据驱动（[CoursePassEstimator.judges]）；心理学开关只影响概率参考值，
 * 不影响血量硬判定（通过/失败、第几首强制结束）。
 */
@Composable
private fun PassEstimateCard(
    course: LxnsCourseApi.Course,
    chunithm: Boolean,
    isShin: Boolean,
) {
    val judges = remember(course, chunithm) { CoursePassEstimator.judges(course, chunithm) }
    val inputs = remember(course.id) {
        mutableStateListOf<List<Int>>().apply {
            CourseQueryStateCache.inputsFor(course, judges.size).forEach { add(it.toList()) }
        }
    }
    var psychEnabled by remember { mutableStateOf(CourseQueryStateCache.psychEnabled) }

    fun setCount(songIndex: Int, judgeIndex: Int, value: Int) {
        val row = inputs[songIndex].toMutableList()
        row[judgeIndex] = value.coerceIn(0, 9999)
        inputs[songIndex] = row
        CourseQueryStateCache.inputsFor(course, judges.size)[songIndex][judgeIndex] = row[judgeIndex]
    }

    val result = remember(inputs.toList(), psychEnabled, course, chunithm) {
        CoursePassEstimator.estimate(course, chunithm, inputs.map { it }, psychEnabled)
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("通过率预估", style = MiuixTheme.textStyles.subtitle,
                    color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                KibaStatusPill(
                    text = if (isShin) "真段位" else "普通段位",
                    color = kibaIconTint(if (isShin) KibaIconTint.RED else KibaIconTint.BLUE),
                    filled = true,
                )
            }
            Spacer(Modifier.height(4.dp))
            val zeroTolerance = course.life > 0 && course.damage.miss >= course.life && course.recover == 0
            Text(
                if (zeroTolerance) "⚠ 零容错段位：仅 ${course.life} 血、不回血，出现 1 个 Miss 即失败。需全程零 Miss 才能通过。"
                else "输入每首曲的判定次数：实时扣血、下首开始时回血，估算通关概率。",
                style = MiuixTheme.textStyles.footnote2,
                color = if (zeroTolerance) kibaIconTint(KibaIconTint.RED)
                        else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

            Spacer(Modifier.height(12.dp))
            course.songs.forEachIndexed { songIndex, song ->
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text("${songIndex + 1}. ${song.title}", style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        judges.forEachIndexed { judgeIndex, judge ->
                            NumberField(
                                label = judge.label, suffix = "−${judge.damage}",
                                value = inputs[songIndex][judgeIndex],
                                onValue = { setCount(songIndex, judgeIndex, it) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            SwitchPreference(
                checked = psychEnabled,
                onCheckedChange = {
                    psychEnabled = it
                    CourseQueryStateCache.psychEnabled = it
                },
                title = "参考心理状态综合评估",
                summary = if (psychEnabled) "已开启：叠加压力/稳定性等参考项（仅供参考，非精确预测）"
                          else "已关闭：仅按剩余血量估算",
            )

            Spacer(Modifier.height(12.dp))
            ResultPanel(result = result, isShin = isShin, psychEnabled = psychEnabled)
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    suffix: String,
    value: Int,
    onValue: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text("$label $suffix", style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Spacer(Modifier.height(2.dp))
        KibaTextField(
            value = if (value == 0) "" else value.toString(),
            onValueChange = { s -> onValue(s.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0) },
            label = "0",
            useLabelAsPlaceholder = true,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ResultPanel(
    result: CoursePassEstimator.Result,
    isShin: Boolean,
    psychEnabled: Boolean,
) {
    KibaPanel {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            if (result.passed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${result.passPercent}%", style = KibaType.display,
                        color = kibaIconTint(if (result.passPercent >= 60) KibaIconTint.GREEN
                        else if (result.passPercent >= 30) KibaIconTint.ORANGE else KibaIconTint.RED))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("预估通关概率", style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Text("通过后剩余血量 ${result.remainingHp}", style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "血量占比 ${result.hpPercent}%" +
                        if (psychEnabled && result.factors.isNotEmpty()) " · 已叠加心理参考项" else "",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                if (result.factors.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    result.factors.forEach { f ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            KibaStatusPill(
                                text = "${f.title} ${if (f.delta >= 0) "+" else ""}${f.delta}",
                                color = kibaIconTint(if (f.delta >= 0) KibaIconTint.GREEN else KibaIconTint.RED),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(f.theory, style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "以上概率含具名心理学理论的启发式类比，仅供参考，非精确预测或心理测量。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                Text("${if (isShin) "无法通过" else "预计失败"} · 0%", style = KibaType.display,
                    color = kibaIconTint(KibaIconTint.RED))
                Spacer(Modifier.height(6.dp))
                Text(
                    if (isShin) "血量在第 ${result.failedAtSong} 首中途归零，游戏被强制结束。剩余血量记 0。"
                    else "血量在第 ${result.failedAtSong} 首归零，认定失败。剩余血量记 0。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text("可调整判定数量再试。", style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
    }
}
