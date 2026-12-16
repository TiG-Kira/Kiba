package com.kira.kiba.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.model.CourseRank
import com.kira.kiba.core.network.LxnsCourseApi
import com.kira.kiba.ui.common.CourseRankBadge
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.difficultyLabel
import com.kira.kiba.ui.common.pageContentPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 段位查询页（落雪 courses 数据源）。
 *
 * 两级选择：
 * 1. 大类（段位认定 / 真段位认定 / 随机段位认定）—— 对应落雪页面 tab；
 * 2. 细分段位（初段/二段…）—— 用落雪同源段位徽章素材展示。
 *
 * 选中后展示该段位的血量 / 回复 / 伤害扣减与曲目列表（4 首固定曲；
 * 随机段位无曲目，仅展示定数范围说明）。曲目点击进本地曲库详情：
 * 落雪曲编号按 standard=原号 / dx=+10000 转成水鱼/DX Rating 本地 id。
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

    // 大类 tab：从 API 的 category 动态提取（数据驱动，落雪新增分类自动出现，不写死）
    var tab by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<Long?>(null) }

    // 分类动态提取：按 API 返回顺序去重（不写死具体分类名）
    val tabs = remember(courses) {
        val seen = LinkedHashSet<String>()
        courses.forEach { seen.add(it.category) }
        seen.toList()
    }

    LaunchedEffect(chunithm) {
        val result = withContext(Dispatchers.IO) { runCatching { LxnsCourseApi.fetch(chunithm) } }
        loading = false
        result.onSuccess { list ->
            courses = list
            if (tab.isBlank()) tab = list.firstOrNull()?.category.orEmpty()
        }.onFailure { error = it.message ?: "段位数据加载失败" }
    }

    val tabCourses = remember(courses, tab) { courses.filter { it.category == tab } }
    val selected = remember(tabCourses, selectedId) {
        tabCourses.firstOrNull { it.id == selectedId }
    }
    // 是否「真段位认定」：数据驱动（该分类下存在 course_rank>=11 的真段位），
    // 而非写死分类中文名；落雪换分类措辞也照样命中。
    val isShinTab = remember(chunithm, tabCourses) {
        !chunithm && tabCourses.any { it.courseRank in 11..23 }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "intro") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "查询舞萌 DX 各段位认定的曲目与血量规则。数据来源：落雪查分器。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            if (loading) {
                item(key = "loading") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "正在加载段位数据…",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            if (error.isNotBlank()) {
                item(key = "error") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "段位数据加载失败",
                                style = MiuixTheme.textStyles.subtitle,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = error,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(10.dp))
                            top.yukonga.miuix.kmp.basic.TextButton(
                                text = "重试",
                                onClick = {
                                    loading = true
                                    error = ""
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching { LxnsCourseApi.fetch(chunithm) }
                                        }
                                        loading = false
                                        result.onSuccess { list ->
                                            courses = list
                                            if (tab.isBlank()) tab = list.firstOrNull()?.category.orEmpty()
                                        }.onFailure { error = it.message ?: "段位数据加载失败" }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (!loading && error.isBlank() && courses.isNotEmpty()) {
                // ── 一级：大类选择 ──
                item(key = "tabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tabs.forEach { t ->
                            val active = t == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (active) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                    )
                                    .clickable {
                                        tab = t
                                        selectedId = null
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = t,
                                    style = MiuixTheme.textStyles.body2,
                                    color = if (active) MiuixTheme.colorScheme.onPrimary
                                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                // ── 二级：细分段位（徽章素材横向选择）──
                item(key = "subtabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        tabCourses.forEach { c ->
                            val active = c.id == selectedId
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (active) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                                    )
                                    .clickable { selectedId = c.id }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (c.courseRank > 0) {
                                    CourseRankBadge(
                                        rank = c.courseRank,
                                        name = c.name,
                                        width = 88.dp,
                                    )
                                } else {
                                    Text(
                                        text = c.name,
                                        style = MiuixTheme.textStyles.body2,
                                        color = if (active) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = c.name,
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = if (active) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }

                // ── 真段位血量归零提示（数据驱动：该分类含真段位即显示）──
                if (isShinTab) {
                    item(key = "shin_warning") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "⚠",
                                    style = MiuixTheme.textStyles.body1,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "$tab：血量一旦归零，本轮游戏会被立刻结束。",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // ── 选中段位详情 ──
                if (selected != null) {
                    item(key = "detail_header") {
                        SectionTitle("${selected.name} · 规则")
                    }
                    item(key = "detail_rule") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selected.courseRank > 0) {
                                        CourseRankBadge(
                                            rank = selected.courseRank,
                                            name = selected.name,
                                            width = 140.dp,
                                        )
                                    } else {
                                        Text(
                                            text = selected.name,
                                            style = MiuixTheme.textStyles.headline2,
                                            color = MiuixTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                RuleRow("初始血量", "${selected.life}")
                                if (selected.recover > 0) RuleRow("每曲回复", "+${selected.recover}")
                                val dmgText = selected.damage.entries(chunithm)
                                    .joinToString(" · ") { (k, v) -> "$k $v" }
                                if (dmgText.isNotBlank()) RuleRow("伤害扣减", dmgText)
                            }
                        }
                    }

                    if (selected.songs.isNotEmpty()) {
                        item(key = "songs_title") {
                            SectionTitle("曲目（${selected.songs.size} 首）")
                        }
                        item(key = "songs") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    selected.songs.forEachIndexed { index, song ->
                                        // 舞萌：dx 谱 +10000 对齐水鱼/DX Rating 本地 id；中二直接用落雪 id
                                        val localId = if (!chunithm && song.type == "dx") {
                                            song.id + 10000
                                        } else {
                                            song.id
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenSong(localId, chunithm) }
                                                .padding(vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = Modifier.width(24.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = song.title,
                                                    style = MiuixTheme.textStyles.body1,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = difficultyLabel(song.difficulty),
                                                    style = MiuixTheme.textStyles.footnote2,
                                                    color = MiuixTheme.colorScheme.primary,
                                                )
                                            }
                                            Text(
                                                text = "›",
                                                style = MiuixTheme.textStyles.body1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (selected.pools.isNotEmpty()) {
                        // 中二随机段位：按「候选曲目组」展示，每组多首可选
                        selected.pools.forEachIndexed { poolIndex, pool ->
                            item(key = "pool_$poolIndex") {
                                SectionTitle("候选组 ${poolIndex + 1}（${pool.size} 首）")
                            }
                            item(key = "pool_cards_$poolIndex") {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                        pool.forEach { song ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onOpenSong(song.id, chunithm) }
                                                    .padding(vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = song.title,
                                                        style = MiuixTheme.textStyles.body1,
                                                        color = MiuixTheme.colorScheme.onSurface,
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = difficultyLabel(song.difficulty),
                                                        style = MiuixTheme.textStyles.footnote2,
                                                        color = MiuixTheme.colorScheme.primary,
                                                    )
                                                }
                                                Text(
                                                    text = "›",
                                                    style = MiuixTheme.textStyles.body1,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                )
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
                                    Text(
                                        text = "随机段位：从符合以下定数范围的曲目中随机抽取（无固定曲目）。",
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    selected.levelRanges.forEach { r ->
                                        val diffs = r.difficulties.joinToString(" / ") { difficultyLabel(it) }
                                        Text(
                                            text = "$diffs　${r.minLevel} - ${r.maxLevel}",
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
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

@Composable
private fun RuleRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}
