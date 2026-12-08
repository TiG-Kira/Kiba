package com.kira.kiba.ui.majdata

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kira.kiba.ui.common.KibaTextButton
import com.kira.kiba.ui.common.KibaTextField
import com.kira.kiba.core.majdata.MajdataClient
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.ui.common.ColoredPrefIcon
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.pageContentPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.preference.OverlaySpinnerPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Majdata.Net 自制谱主页（舞萌限定入口）：
 *
 * - 登录态卡：已登录展示个人资料（头像 / 昵称 / 简介 / 加入日期）+ 退出登录；
 *   未登录给引导卡（浏览无需登录，登录仅用于个人主页 / 上传记录）；
 * - 最近上传：已登录用户的作品列表（结构同列表条目）；
 * - 浏览：最新 / 最热排序 + 标题/作者搜索；
 * - 条目卡：封面 + 曲名 / 曲师 / 谱师 / 难度行（levels 7 槽，空串 = 无该难度）。
 *
 * 条目点击进入谱面详情页（[KibaSubPage.MajdataChartDetail]）。
 */

/**
 * Majdata levels 槽位（E/B/A/EX/MAS/RM/宴 顺序）→ 本体难度类型。
 * 本体枚举无 EASY（maimai DX 从 BASIC 起槽），E 槽并入 BASIC 取色。
 */
internal val MAJDATA_LEVEL_TYPES = listOf(
    DifficultyType.BASIC,
    DifficultyType.BASIC,
    DifficultyType.ADVANCED,
    DifficultyType.EXPERT,
    DifficultyType.MASTER,
    DifficultyType.REMASTER,
    DifficultyType.UTAGE,
)

/** Majdata 排序档位（站点 sort 参数）。 */
private val SORT_OPTIONS = listOf("latest" to "最新", "hot" to "最热")

@Composable
fun MajdataScreen(
    scrollBehavior: ScrollBehavior,
    onOpenLogin: () -> Unit = {},
    onOpenChart: (chartId: String) -> Unit = {},
    onOpenProfile: (username: String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    // 登录态走 MajdataClient 单一事实源（StateFlow）：登录二级页返回后立即生效
    val loggedIn by MajdataClient.isLoggedInFlow.collectAsState()
    // 浏览状态
    var sortIndex by remember { mutableIntStateOf(0) }
    var searchText by remember { mutableStateOf("") }
    var appliedSearch by remember { mutableStateOf("") }
    var listBusy by remember { mutableStateOf(false) }
    var listError by remember { mutableStateOf<String?>(null) }
    // 搜索防抖：输入停 400ms 后才发起请求
    LaunchedEffect(searchText) {
        delay(400)
        if (searchText != appliedSearch) appliedSearch = searchText.trim()
    }

    val charts by produceState<List<MajdataClient.MajChartSummary>>(
        initialValue = emptyList(),
        sortIndex, appliedSearch, loggedIn,
    ) {
        listBusy = true
        listError = null
        runCatching {
            val (sort, label) = SORT_OPTIONS[sortIndex]
            if (appliedSearch.isNotBlank()) {
                MajdataClient.list(search = appliedSearch)
            } else {
                MajdataClient.list(sort = sort)
            }
        }.onSuccess {
            value = it
        }.onFailure { e ->
            listError = e.message
        }
        listBusy = false
    }

    // 已登录：个人资料 + 最近上传
    val profile by produceState<MajdataClient.MajProfile?>(initialValue = null, loggedIn) {
        if (loggedIn) {
            value = runCatching { MajdataClient.profile() }.getOrNull()
        } else {
            value = null
        }
    }
    val recent by produceState<List<MajdataClient.MajChartSummary>>(
        initialValue = emptyList(), loggedIn, profile?.username,
    ) {
        val name = profile?.username
        value = if (loggedIn && !name.isNullOrBlank()) {
            // 站点 account/recent 实为「最近游玩成绩」；自己的上传走 maichart/list 的 uploader: 搜索
            runCatching { MajdataClient.uploads(name) }.getOrElse { emptyList() }
        } else emptyList()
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
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 登录态卡 ──
            item(key = "account_title") { SectionTitle("Majdata.Net 账号") }
            item(key = "account_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = CardDefaults.InsideMargin,
                ) {
                    if (loggedIn) {
                        val p = profile
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .then(
                                    p?.username?.takeIf { it.isNotBlank() }?.let { name ->
                                        Modifier.clickable { onOpenProfile(name) }
                                    } ?: Modifier
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = p?.avatarId?.let { MajdataClient.avatarUrl(it) },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MiuixTheme.colorScheme.surfaceVariant),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p?.nickname?.takeIf { it.isNotBlank() }
                                        ?: MajdataClient.currentUsername(),
                                    style = MiuixTheme.textStyles.title3,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                p?.introduction?.takeIf { it.isNotBlank() }?.let { intro ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = intro,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                p?.joinDate?.takeIf { it.isNotBlank() }?.let { join ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "加入于 ${join.take(10)}",
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                        if (p != null) {
                            Text(
                                text = "点击卡片进入用户主页",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        if (p == null) {
                            Text(
                                text = "正在获取个人资料…",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    } else {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "未登录 Majdata.Net。浏览与下载自制谱无需登录；" +
                                    "登录后可在下方展示个人主页与最近上传的作品。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                KibaTextButton(
                                    text = "登录 Majdata",
                                    onClick = onOpenLogin,
                                )
                            }
                        }
                    }
                }
            }
            if (loggedIn) {
                item(key = "logout_row") {
                    KibaTextButton(
                        text = "退出 Majdata 登录",
                        onClick = {
                            scope.launch { MajdataClient.logout() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ── 最近上传（已登录） ──
            if (loggedIn && recent.isNotEmpty()) {
                item(key = "recent_title") { SectionTitle("最近上传") }
                itemsIndexed(recent, key = { _, c -> "recent_${c.id}" }) { _, chart ->
                    ChartCard(chart = chart, onClick = { onOpenChart(chart.id) })
                }
            }

            // ── 浏览 ──
            item(key = "browse_title") { SectionTitle("自制谱浏览") }
            item(key = "browse_controls") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = CardDefaults.InsideMargin,
                ) {
                    OverlaySpinnerPreference(
                        items = SORT_OPTIONS.map { DropdownItem(text = it.second) },
                        selectedIndex = sortIndex,
                        title = "排序方式",
                        summary = SORT_OPTIONS[sortIndex].second,
                        startAction = { ColoredPrefIcon(MiuixIcons.Music, KibaIconTint.BLUE) },
                        onSelectedIndexChange = { sortIndex = it },
                    )
                }
            }
            item(key = "search_field") {
                KibaTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    label = "搜索曲名 / 作者",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "status_row") {
                val statusText = when {
                    listBusy -> "加载中…"
                    listError != null -> "加载失败：${listError}"
                    charts.isEmpty() -> "暂无条目"
                    else -> "共 ${charts.size} 个作品"
                }
                Text(
                    text = statusText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            itemsIndexed(charts, key = { _, c -> "chart_${c.id}" }) { _, chart ->
                ChartCard(chart = chart, onClick = { onOpenChart(chart.id) })
            }
            item(key = "bottom_space") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** 列表条目卡：封面 + 曲名 / 曲师 / 谱师 / 难度行。 */
@Composable
internal fun ChartCard(chart: MajdataClient.MajChartSummary, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = CardDefaults.InsideMargin,
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = MajdataClient.imageUrl(chart.id),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chart.title.ifBlank { "（未命名）" },
                    style = MiuixTheme.textStyles.title4,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (chart.artist.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = chart.artist,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (chart.designer.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "谱师：${chart.designer}",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val levels = chart.levels.mapIndexedNotNull { idx, lv ->
                    if (lv.isNullOrBlank()) null else difficultyColor(MAJDATA_LEVEL_TYPES[idx]) to lv
                }
                if (levels.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        levels.take(6).forEach { (color, lv) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(color.copy(alpha = 0.18f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = lv,
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = color,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
