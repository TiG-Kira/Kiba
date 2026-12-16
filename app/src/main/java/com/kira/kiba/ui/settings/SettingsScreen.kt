package com.kira.kiba.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kira.kiba.BuildConfig
import com.kira.kiba.core.account.CustomAvatar
import com.kira.kiba.core.account.DivingFishAccount
import com.kira.kiba.core.account.LxnsAccount
import com.kira.kiba.core.data.ChuniRecordSync
import com.kira.kiba.core.data.ChuniSongSync
import com.kira.kiba.core.data.SongDataSync
import com.kira.kiba.core.repository.SongWithChartRepository
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.ScoreSource
import com.kira.kiba.core.state.KibaState
import com.kira.kiba.core.utils.BrowserJump
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.core.utils.CacheCleaner
import com.kira.kiba.core.utils.DeviceGrade
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.KibaStatRow
import com.kira.kiba.ui.common.KibaStatTile
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.navigation.LocalHomeMiniPlayerInset
import com.kira.kiba.ui.material.restartMainActivity
import com.kira.kiba.ui.material.MaterialFamily
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.material.KibaGlassDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import com.kira.kiba.ui.common.OverlaySpinnerPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.size

/**
 * 设置页 ArrowPreference 的左侧功能图标（HyperOS 设置风格：次要色单色图标）。
 */
@Composable
private fun PrefIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: com.kira.kiba.ui.common.KibaIconTint,
) {
    com.kira.kiba.ui.common.ColoredPrefIcon(icon = icon, tint = tint)
}

/**
 * 设置页（严格 miuix preference 规范：ArrowPreference / SwitchPreference / OverlaySpinnerPreference）。
 */
@Composable
fun SettingsScreen(
    scrollBehavior: ScrollBehavior,
    onOpenLlmConfig: () -> Unit,
    onOpenAgentMemory: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDeviceScore: () -> Unit,
    onOpenAvatarCrop: () -> Unit,
    onOpenMaterialMix: () -> Unit = {},
) {
    val context = LocalContext.current
    val themeMode by KibaState.themeMode.collectAsState()
    val dynamicColor by KibaState.dynamicColor.collectAsState()
    val syncState by SongDataSync.state.collectAsState()
    val updateAvailable by SongDataSync.updateAvailable.collectAsState()
    // 中二侧同步状态与版本号：设置页的「曲库更新」现在是**两边一起更**，摘要要能同时反映两边的状态
    val chuniSyncState by ChuniSongSync.state.collectAsState()
    var llmOn by remember { mutableStateOf(SpUtil.isLlmEnabled()) }
    var coverSource by remember { mutableStateOf(SpUtil.getCoverSource()) }
    var showCoverSource by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // ── 材质与特效 ──
    // 评分在启动时评测并落盘，这里只做展示与手动重评
    var advancedOn by remember { mutableStateOf(SpUtil.isAdvancedMaterialEnabled()) }
    var materialFamily by remember { mutableStateOf(SpUtil.getMaterialFamily()) }
    // 曲库页国服主题（动态背景 + 顶栏/底栏着色）：门槛 75 分，独立于真·高级材质总开关。
    var songThemeBgOn by remember { mutableStateOf(SpUtil.isSongThemeBgEnabled()) }
    val bgPasses = remember { SpUtil.getDeviceScore() >= DeviceGrade.DYNAMIC_BG_SCORE }
    var advanceChartsOn by remember { mutableStateOf(SpUtil.isShowAdvanceCharts()) }
    var advanceChartsMsg by remember { mutableStateOf<String?>(null) }
    // 评分本身在独立页面（DeviceScoreScreen）里重新评测，这里只需要「是否达标」这一个布尔：
    // 页面返回时本组合会重建，remember 重新读一次 SpUtil，分数变化自动反映到开关可用性上。
    val passes = remember { SpUtil.getDeviceScore() >= DeviceGrade.PASS_SCORE }

    // ── 图片缓存手动清理（Coil 缓存 + Agent 歌单未使用的历史封面）──
    var coverCacheMsg by remember { mutableStateOf<String?>(null) }
    var clearingCovers by remember { mutableStateOf(false) }
    var showCoverClearConfirm by remember { mutableStateOf(false) }

    // ── 网络缓存手动清理（majdata 会话 + WebView 全部 Cookie/缓存）──
    var netCacheMsg by remember { mutableStateOf<String?>(null) }
    var clearingNet by remember { mutableStateOf(false) }
    var showNetClearConfirm by remember { mutableStateOf(false) }

    // ── 插件安装结果（设置页尾部统一弹窗提示成功 / 失败）──
    var installResult by remember { mutableStateOf<String?>(null) }
    var installOk by remember { mutableStateOf(false) }
    // 插件卸载（顶层状态：确认对话框与列表刷新跨 item 作用域共享）
    var uninstallTick by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<Pair<String, String>?>(null) }

    // ── 查分器数据源（舞萌 / 中二各自独立） ──
    var maimaiSource by remember { mutableStateOf(SpUtil.getScoreSource(GameType.MAIMAI)) }
    var chuniSource by remember { mutableStateOf(SpUtil.getScoreSource(GameType.CHUNITHM)) }
    val lxnsState by LxnsAccount.state.collectAsState()

    // 自定义头像状态：保存 / 移除后摘要要跟着变（StateFlow，无需重进页面）
    val customAvatar by CustomAvatar.state.collectAsState()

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
            // 主页迷你播放条常驻（正在播放即可）：底部垫高随 MainScreen 统一动画过渡
            contentPadding = pageContentPadding(
                bottomExtra = 16.dp + LocalHomeMiniPlayerInset.current,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 概览：三块关键状态（版本 / 当前材质 / 设备评分）──
            // 原来这些数字散落在各个 preference 的副标题里，进设置页第一眼看不到「我现在跑在什么档位」。
            // 概览行只读，不承担交互——要改哪一项，下面各自有开关。
            item(key = "overview") {
                KibaPanel {
                    KibaStatRow(modifier = Modifier.padding(14.dp)) {
                        KibaStatTile(
                            label = "版本",
                            value = BuildConfig.VERSION_NAME,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        KibaStatTile(
                            label = "材质",
                            value = if (advancedOn) MaterialFamily.of(materialFamily).label else "标准",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        KibaStatTile(
                            label = "设备评分",
                            value = "${SpUtil.getDeviceScore()}",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            accent = if (passes) null else MiuixTheme.colorScheme.error,
                        )
                    }
                }
            }

            // ── 外观 ──
            item(key = "appearance_title") {
                SectionTitle(
                    text = "外观",
                    trailing = when (themeMode) {
                        KibaState.ThemeMode.System -> "跟随系统"
                        KibaState.ThemeMode.Light -> "浅色"
                        KibaState.ThemeMode.Dark -> "深色"
                    },
                )
            }
            item(key = "appearance_card") {
                KibaPanel {
                    OverlaySpinnerPreference(
                        items = listOf(
                            DropdownItem(text = "跟随系统"),
                            DropdownItem(text = "浅色"),
                            DropdownItem(text = "深色"),
                        ),
                        selectedIndex = themeMode.ordinal,
                        title = "主题",
                        summary = when (themeMode) {
                            KibaState.ThemeMode.System -> "跟随系统"
                            KibaState.ThemeMode.Light -> "浅色"
                            KibaState.ThemeMode.Dark -> "深色"
                        },
                        startAction = { PrefIcon(MiuixIcons.Theme, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                        onSelectedIndexChange = { index ->
                            KibaState.ThemeMode.values().getOrNull(index)
                                ?.let { KibaState.setThemeMode(it) }
                        },
                    )
                    SwitchPreference(
                        checked = dynamicColor,
                        onCheckedChange = { KibaState.setDynamicColor(it) },
                        title = "动态取色",
                        summary = if (dynamicColor) "已开启（跟随壁纸取色）" else "已关闭",
                        startAction = { PrefIcon(MiuixIcons.Tune, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                    )
                    // 账户页顶部封面：自定义优先，没设就回落到自动抓取 / 默认头像。
                    ArrowPreference(
                        title = "自定义头像",
                        summary = if (customAvatar.hasImage) {
                            "已设置 · 显示在账户页顶部封面"
                        } else {
                            "未设置 · 上传并裁切为 1:1"
                        },
                        startAction = { PrefIcon(MiuixIcons.Image, com.kira.kiba.ui.common.KibaIconTint.CYAN) },
                        onClick = onOpenAvatarCrop,
                    )
                }
            }

            // ── 材质与特效 ──
            // 组名不再叫「真·高级材质」：这一组里除了那个开关，还包含设备评分与材质风格，
            // 用总开关的名字当组名会让「评分」「风格」看起来像是它的子项。
            item(key = "material_title") { SectionTitle("材质", trailing = if (advancedOn) MaterialFamily.of(materialFamily).label else "标准") }
            item(key = "material_card") {
                KibaPanel {
                    // 摘要只留一句引导：分数 / 档位 / 六项明细 / 重新评分都在独立页面里，
                    // 挤在 preference 副标题的三行小字里既看不清也不好点。
                    ArrowPreference(
                        title = "设备性能评分",
                        summary = "决定高级材质与转场动画的可用档位",
                        startAction = { PrefIcon(MiuixIcons.MemoryFunction, com.kira.kiba.ui.common.KibaIconTint.ORANGE) },
                        onClick = onOpenDeviceScore,
                    )
                    SwitchPreference(
                        checked = advancedOn,
                        onCheckedChange = {
                            advancedOn = it
                            SpUtil.setAdvancedMaterialEnabled(it)
                            // 全局 CompositionLocal 变了重启最干净（切换后会回到主屏）
                            context.restartMainActivity()
                        },
                        title = "启用真·高级材质",
                        summary = when {
                            !passes -> "设备评分低于 ${DeviceGrade.PASS_SCORE}，不可用"
                            advancedOn ->
                                "已开启 · ${MaterialFamily.of(materialFamily).label}"
                            else -> "已关闭 · 使用标准 miuix 质感"
                        },
                        enabled = passes,
                        startAction = { PrefIcon(MiuixIcons.Layers, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                    )
                    // 4.3.5：曲库页国服主题（动态背景 + 顶栏/底栏主题色）。与真·高级材质解耦，
                    // 标准 miuix 皮肤下也能用；但动态背景开销高，门槛 75 分。
                    SwitchPreference(
                        checked = songThemeBgOn,
                        onCheckedChange = {
                            songThemeBgOn = it
                            SpUtil.setSongThemeBgEnabled(it)
                            // CompositionLocal 与背景组合都依赖该值，重启最干净
                            context.restartMainActivity()
                        },
                        title = "曲库页使用当前国服主题",
                        summary = when {
                            !bgPasses -> "设备评分低于 ${DeviceGrade.DYNAMIC_BG_SCORE}，不可用"
                            songThemeBgOn -> "已开启 · 曲库动态背景 + 主题色顶栏"
                            else -> "已关闭 · 曲库页保持原样"
                        },
                        enabled = bgPasses,
                        startAction = { PrefIcon(MiuixIcons.Image, com.kira.kiba.ui.common.KibaIconTint.PINK) },
                    )
                    // 风格选择：三档（柔光玻璃+ / 液态玻璃 / 混搭），实现差异很大
                    //（液态是胶囊 + 透镜着色器，柔光是取景柔化，混搭按区域各选一种），
                    // 都涉及全局 CompositionLocal，改完同样走 Activity 重启落地。
                    // STANDARD（标准 miuix）只在混搭「标题栏和对话框」区域可选，不作为全局档位。
                    val families = listOf(
                        MaterialFamily.SOFT,
                        MaterialFamily.LIQUID,
                        MaterialFamily.MIX,
                    )
                    OverlaySpinnerPreference(
                        items = families.map { DropdownItem(text = it.label) },
                        selectedIndex = families.indexOf(MaterialFamily.of(materialFamily))
                            .coerceAtLeast(0),
                        title = "材质风格",
                        summary = MaterialFamily.of(materialFamily).summary,
                        startAction = { PrefIcon(MiuixIcons.Filter, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                        enabled = passes && advancedOn,
                        onSelectedIndexChange = { index ->
                            val picked = families.getOrNull(index) ?: return@OverlaySpinnerPreference
                            if (picked.name == materialFamily) return@OverlaySpinnerPreference
                            materialFamily = picked.name
                            SpUtil.setMaterialFamily(picked.name)
                            context.restartMainActivity()
                        },
                    )
                    // 混搭自定义入口：只在选中混搭且高级材质可用时出现。
                    // 配置页内改动写 SpUtil 后由配置页自行重启落地。
                    if (passes && advancedOn && MaterialFamily.of(materialFamily) == MaterialFamily.MIX) {
                        ArrowPreference(
                            title = "配置混搭材质",
                            summary = "标题栏和对话框 / 标题栏按钮 / 导航栏 各选一种材质",
                            startAction = { PrefIcon(MiuixIcons.Tune, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                            onClick = onOpenMaterialMix,
                        )
                    }
                }
            }

            // ── 舞萌曲库 ──
            item(key = "maimai_data_title") { SectionTitle("舞萌曲库") }
            item(key = "maimai_data_card") {
                KibaPanel {
                    SwitchPreference(
                        checked = advanceChartsOn,
                        onCheckedChange = { on ->
                            advanceChartsOn = on
                            SpUtil.setShowAdvanceCharts(on)
                            advanceChartsMsg = "正在更新曲库…"
                            scope.launch {
                                val ok = SongDataSync.reimportForAdvanceToggle(context)
                                advanceChartsMsg = if (ok) {
                                    if (on) "已载入超前谱面（日服数据，来自 Dxrating Net）" else "已恢复国服曲库"
                                } else "曲库更新失败，请稍后重试"
                            }
                        },
                        title = "显示超前谱面信息 (舞萌)",
                        summary = advanceChartsMsg ?: if (advanceChartsOn) {
                            "已开启 · 国服未上线曲目标记超前/日限/非国服，归「超前谱面」分类"
                        } else {
                            "关闭 · 仅显示国服已上线曲目"
                        },
                        startAction = { PrefIcon(MiuixIcons.Layers, com.kira.kiba.ui.common.KibaIconTint.ORANGE) },
                    )
                    // 超前曲显示位置：平铺列表整块前移 / 后移，「超前谱面」分组随之置顶 / 沉底
                    var advanceFirstOn by remember { mutableStateOf(SpUtil.isAdvanceSongsFirst()) }
                    if (advanceChartsOn) {
                        SwitchPreference(
                            checked = advanceFirstOn,
                            onCheckedChange = { on ->
                                advanceFirstOn = on
                                SongWithChartRepository.setAdvanceSongsFirst(on)
                            },
                            title = "超前曲库居前显示",
                            summary = if (advanceFirstOn) {
                                "开启 · 「超前谱面」显示在曲库最前（当前行为）"
                            } else {
                                "关闭 · 「超前谱面」显示在曲库最后"
                            },
                            startAction = { PrefIcon(MiuixIcons.Layers, com.kira.kiba.ui.common.KibaIconTint.ORANGE) },
                        )
                    }
                }
            }

            // ── Agent ──
            item(key = "agent_title") { SectionTitle("Agent") }
            item(key = "agent_card") {
                KibaPanel {
                    SwitchPreference(
                        checked = llmOn,
                        onCheckedChange = {
                            llmOn = it
                            SpUtil.setLlmEnabled(it)
                        },
                        title = "启用 LLM 对话",
                        summary = if (llmOn) {
                            "开放问题交由模型回答"
                        } else {
                            "仅本地逻辑与网页搜索"
                        },
                        startAction = { PrefIcon(MiuixIcons.Messages, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                    )
                    ArrowPreference(
                        title = "Agent 模型配置",
                        summary = if (llmOn) {
                            "${SpUtil.getLlmBaseUrl()} · ${SpUtil.getLlmModel()}"
                        } else {
                            "OpenAI 兼容端点：官方 / 中转 / 本地"
                        },
                        startAction = { PrefIcon(MiuixIcons.AiScan, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                        onClick = onOpenLlmConfig,
                    )
                    // 摘要不能只 remember 一次：进编辑页改完回来，条数要跟着刷新。
                    // key 用条目数没有响应性，干脆每次重组都读 SpUtil（很便宜）。
                    ArrowPreference(
                        title = "长期记忆",
                        summary = run {
                            val n = SpUtil.getAgentMemoryCount()
                            when {
                                !SpUtil.isAgentMemoryEnabled() ->
                                    if (n > 0) "已关闭 · 保留 $n 条" else "已关闭"
                                n > 0 -> "已记住 $n 条"
                                else -> "跨会话记录偏好与要求"
                            }
                        },
                        startAction = { PrefIcon(MiuixIcons.Notes, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                        onClick = onOpenAgentMemory,
                    )
                    // 「畅听」页 Agent 歌单的自动更新间隔（进畅听时比对上次生成时间）
                    val intervalOptions = listOf(6, 12, 24, 48, 72)
                    var agentInterval by remember {
                        mutableIntStateOf(SpUtil.getAgentPlaylistIntervalHours())
                    }
                    OverlaySpinnerPreference(
                        items = intervalOptions.map { DropdownItem(text = "$it 小时") },
                        selectedIndex = intervalOptions.indexOf(agentInterval).coerceAtLeast(0),
                        title = "Agent 歌单更新间隔",
                        // 实际行为：进「畅听」时比对上次生成时间，过期就**追加一张新歌单**，
                        // 旧歌单原样留在历史里（3.0 起是历史存档，不再覆盖）。
                        // 没配 LLM 时不会触发，所以一并写进摘要，免得用户以为设置失效。
                        summary = "距上次生成超过 $agentInterval 小时时，进入畅听页追加一张新歌单",
                        startAction = { PrefIcon(MiuixIcons.Refresh, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                        onSelectedIndexChange = { idx ->
                            val hours = intervalOptions.getOrElse(idx) { 24 }
                            agentInterval = hours
                            SpUtil.setAgentPlaylistIntervalHours(hours)
                        },
                    )
                }
            }

            // ── 查分器工具 ──
            // ── 查分器数据源 ──
            // 两个游戏各选一个源，互不影响（例如舞萌用水鱼、中二用落雪）。
            item(key = "source_title") { SectionTitle("成绩源") }
            item(key = "source_card") {
                KibaPanel {
                    // 本地扩展宿主：常规源之后可能追加扩展源选项（无扩展注册时为空，行为不变）
                    // 必须在此收集直连账户版本号：选完扩展源后插件推版本号，本 item 立即重组刷新
                    // spinner / summary——否则 maimaiSource 本来就是水鱼时没有任何状态变化，
                    // 界面会一直停留在旧源显示（看起来像「选了没生效」）。
                    val directVersion by com.kira.kiba.core.host.AppExtensions.directAccountVersion.collectAsState()
                    val extSources = remember(directVersion) {
                        com.kira.kiba.core.host.AppExtensions.extraScoreSources(GameType.MAIMAI)
                    }
                    val extMaimai = remember(directVersion) {
                        com.kira.kiba.core.host.AppExtensions.activeExtraSource(GameType.MAIMAI)
                    }
                    OverlaySpinnerPreference(
                        items = (ScoreSource.entries.map { DropdownItem(text = it.label) } +
                            extSources.map { DropdownItem(text = it.label) }),
                        selectedIndex = if (extMaimai != null) ScoreSource.entries.size + extSources.indexOfFirst { it.key == extMaimai.key } else maimaiSource.ordinal,
                        title = "舞萌成绩源",
                        summary = if (extMaimai != null) {
                            extMaimai.summary
                        } else {
                            scoreSourceSummary(maimaiSource, lxnsState.bound, GameType.MAIMAI)
                        },
                        startAction = { PrefIcon(MiuixIcons.CloudFill, com.kira.kiba.ui.common.KibaIconTint.BLUE) },
                        onSelectedIndexChange = { index ->
                            val extIndex = index - ScoreSource.entries.size
                            if (extIndex >= 0 && extIndex < extSources.size) {
                                maimaiSource = ScoreSource.WATER_FISH
                                com.kira.kiba.core.host.AppExtensions.onExtraSourcePicked(GameType.MAIMAI, extIndex)
                            } else {
                                ScoreSource.entries.getOrNull(index)?.let { picked ->
                                    maimaiSource = picked
                                    SpUtil.setScoreSource(GameType.MAIMAI, picked)
                                    com.kira.kiba.core.host.AppExtensions.onRegularSourcePicked(GameType.MAIMAI)
                                    // 切源后立刻按新源刷新一次；用应用级作用域触发，
                                    // 避免离开设置页（UI 协程取消）把刷新掐死在半路、Rating 卡卡在「正在获取成绩…」
                                    DivingFishAccount.refreshRecordsAsync()
                                }
                            }
                        },
                    )
                    val extSourcesChuni = com.kira.kiba.core.host.AppExtensions.extraScoreSources(GameType.CHUNITHM)
                    val extChuni = com.kira.kiba.core.host.AppExtensions.activeExtraSource(GameType.CHUNITHM)
                    OverlaySpinnerPreference(
                        items = (ScoreSource.entries.map { DropdownItem(text = it.label) } +
                            extSourcesChuni.map { DropdownItem(text = it.label) }),
                        selectedIndex = if (extChuni != null) ScoreSource.entries.size + extSourcesChuni.indexOfFirst { it.key == extChuni.key } else chuniSource.ordinal,
                        title = "中二成绩源",
                        summary = if (extChuni != null) {
                            extChuni.summary
                        } else {
                            scoreSourceSummary(chuniSource, lxnsState.bound, GameType.CHUNITHM)
                        },
                        startAction = { PrefIcon(MiuixIcons.CloudFill, com.kira.kiba.ui.common.KibaIconTint.BLUE) },
                        onSelectedIndexChange = { index ->
                            val extIndex = index - ScoreSource.entries.size
                            if (extIndex >= 0 && extIndex < extSourcesChuni.size) {
                                chuniSource = ScoreSource.WATER_FISH
                                com.kira.kiba.core.host.AppExtensions.onExtraSourcePicked(GameType.CHUNITHM, extIndex)
                            } else {
                                ScoreSource.entries.getOrNull(index)?.let { picked ->
                                    chuniSource = picked
                                    SpUtil.setScoreSource(GameType.CHUNITHM, picked)
                                    com.kira.kiba.core.host.AppExtensions.onRegularSourcePicked(GameType.CHUNITHM)
                                    ChuniRecordSync.refreshAsync()
                                }
                            }
                        },
                    )
                    // 落雪账户登录入口已迁至「我」页查分器组（与水鱼账户登录并排），此处不再重复。
                }
            }

            // ── 查分器工具已整组迁至「我」页查分器组（2.3.0）──
            // 设置页只保留「数据源」这种纯配置项：登录态 + 机台更新 / 二维码导入放在同一处，
            // 用户不必在两页之间来回找「上传成绩该从哪进」。

            // ── 数据 ──
            item(key = "data_title") { SectionTitle("数据") }
            item(key = "data_card") {
                KibaPanel {
                ArrowPreference(
                    title = "自定义封面源",
                    summary = coverSource.ifBlank { "使用内置候选链（水鱼 CDN + 官网镜像）" }
                        .let { if (coverSource.isBlank()) it else coverSource },
                    startAction = { PrefIcon(MiuixIcons.Photos, com.kira.kiba.ui.common.KibaIconTint.CYAN) },
                    onClick = { showCoverSource = true },
                )
                // 版本号在同步结束（SyncState 变化）后重新读取：SpUtil 里的版本不是 snapshot state，
                // 只在 remember 里读一次的话，更新完摘要会停在旧版本号直到离开页面。
                val maimaiVersion = remember(syncState) {
                    SpUtil.getDataVersion().takeIf { it.isNotBlank() && it != "0" }
                }
                val chuniVersion = remember(chuniSyncState) {
                    ChuniSongSync.getLocalVersion().takeIf { it.isNotBlank() }
                }
                val maimaiBusy = syncState is SongDataSync.SyncState.Checking ||
                    syncState is SongDataSync.SyncState.Downloading
                val chuniBusy = chuniSyncState is ChuniSongSync.SyncState.Syncing
                ArrowPreference(
                    title = "曲库更新",
                    summary = buildString {
                        append("舞萌 ").append(maimaiVersion ?: "未同步")
                        append(" · 中二 ").append(chuniVersion ?: "未同步")
                        append("\n")
                        append(
                            when {
                                maimaiBusy -> when (val s = syncState) {
                                    is SongDataSync.SyncState.Downloading ->
                                        "下载中 ${s.received / 1024} / ${s.total / 1024} KB"
                                    else -> "正在检查更新"
                                }
                                chuniBusy -> "正在同步中二曲库"
                                syncState is SongDataSync.SyncState.Failed ->
                                    "更新失败：${(syncState as SongDataSync.SyncState.Failed).message}"
                                chuniSyncState is ChuniSongSync.SyncState.Failed ->
                                    "中二更新失败：${(chuniSyncState as ChuniSongSync.SyncState.Failed).message}"
                                updateAvailable != null -> "发现新版本 $updateAvailable"
                                else -> "同时更新两个游戏的曲库"
                            }
                        )
                    },
                    startAction = { PrefIcon(MiuixIcons.Refresh, com.kira.kiba.ui.common.KibaIconTint.GREEN) },
                    onClick = {
                        if (!maimaiBusy && !chuniBusy) {
                            // 两边一起更：舞萌沿用「有新版本才下载」，中二曲库小、直接全量刷新。
                            // 设置页不点亮曲目页的进度卡（showProgress = false），进度看本行摘要。
                            KibaState.refreshAllSongData(context, showProgress = false)
                        }
                    },
                )
                ArrowPreference(
                    title = "清理图片缓存",
                    summary = when {
                        clearingCovers -> "正在清理…"
                        coverCacheMsg != null -> coverCacheMsg
                        else -> "清空封面与分享图缓存，离线时需重新联网加载"
                    },
                    startAction = { PrefIcon(MiuixIcons.Clear, com.kira.kiba.ui.common.KibaIconTint.RED) },
                    onClick = {
                        if (!clearingCovers) {
                            coverCacheMsg = null
                            showCoverClearConfirm = true
                        }
                    },
                    enabled = !clearingCovers,
                )
                ArrowPreference(
                    title = "清除网络缓存",
                    summary = when {
                        clearingNet -> "正在清除…"
                        netCacheMsg != null -> netCacheMsg
                        else -> "清除 majdata 会话与内置浏览器的 Cookie、缓存" +
                            "，用于处理 already logged in 这类登录残留"
                    },
                    startAction = { PrefIcon(MiuixIcons.Clear, com.kira.kiba.ui.common.KibaIconTint.RED) },
                    onClick = {
                        if (!clearingNet) {
                            netCacheMsg = null
                            showNetClearConfirm = true
                        }
                    },
                    enabled = !clearingNet,
                )
                }
            }

            // ── 插件 ──
            // 插件以 zip 包形式经系统文件选择器导入（zip + dex，DexClassLoader 动态加载），
            // 支持多插件并存；官方签名插件开放全部接口，社区插件功能受限（数据流类挂接点不参与）。
            item(key = "plugin_title") { SectionTitle("插件") }
            item(key = "plugin_card") {
                val plugins = remember(uninstallTick, installResult) {
                    com.kira.kiba.core.host.AppExtensions.pluginInfos()
                }
                val appCtx = context.applicationContext as android.app.Application
                val pluginPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            com.kira.kiba.core.host.PluginLoader.install(context, uri, appCtx)
                        }.fold(
                            onSuccess = { result ->
                                val info = result.info
                                installOk = true
                                // 升级语义：同 id 导入 = 覆盖升级（数据保留），提示与首装区分
                                installResult = if (result.upgraded) {
                                    val from = result.oldVersion?.takeIf { it.isNotBlank() } ?: "未知版本"
                                    "插件「${info.name}」已升级（$from → ${info.version}），" +
                                        "激活状态与配置已保留" +
                                        if (info.trusted) " · 官方签名" else " · 社区插件（功能受限）"
                                } else {
                                    "插件「${info.name}」安装成功（${info.version}）" +
                                        if (info.trusted) " · 官方签名" else " · 社区插件（功能受限）"
                                }
                            },
                            onFailure = { e ->
                                installOk = false
                                installResult = e.message ?: "安装失败：未知错误"
                            },
                        )
                    }
                }
                KibaPanel {
                    ArrowPreference(
                        title = "导入插件",
                        summary = "选择 .zip 插件包",
                        startAction = { PrefIcon(MiuixIcons.Add, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                        onClick = {
                            pluginPicker.launch(
                                arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
                            )
                        },
                    )
                    plugins.forEach { plugin ->
                        // tick：启停走插件回调（无 StateFlow），计数触发重组重读状态
                        var enabledTick by remember(plugin.id) { mutableIntStateOf(0) }
                        val enabled = remember(enabledTick) {
                            com.kira.kiba.core.host.AppExtensions.pluginEnabled(plugin.id)
                        }
                        SwitchPreference(
                            checked = enabled,
                            onCheckedChange = { want ->
                                if (want) {
                                    // 插件可能拒绝启用（验证未通过）并自行打开验证页面
                                    com.kira.kiba.core.host.AppExtensions.onPluginEnableRequested(plugin.id, context)
                                } else {
                                    com.kira.kiba.core.host.AppExtensions.onPluginDisabled(plugin.id, context)
                                }
                                enabledTick++
                            },
                            title = plugin.name + if (plugin.trusted) "" else "（社区）",
                            summary = "v${plugin.version} · " + if (enabled) "已启用" else "未启用",
                            startAction = { PrefIcon(MiuixIcons.Tune, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                            endActions = {
                                // 卸载入口：点击弹确认对话框，确认后注销运行时实例并删除安装目录
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null,
                                    ) { pendingDelete = plugin.id to plugin.name },
                                ) {
                                    PrefIcon(MiuixIcons.Delete, com.kira.kiba.ui.common.KibaIconTint.RED)
                                }
                            },
                        )
                    }
                    if (plugins.isEmpty()) {
                        ArrowPreference(
                            title = "暂无已安装的插件",
                            summary = "通过上方「导入插件」安装",
                            enabled = false,
                            startAction = { PrefIcon(MiuixIcons.Tune, com.kira.kiba.ui.common.KibaIconTint.PURPLE) },
                        )
                    }
                }
            }

            // ── 关于 ──
            item(key = "about_title") { SectionTitle("关于") }
            item(key = "about_card") {
                KibaPanel {
                    ArrowPreference(
                        title = "关于 Kiba",
                        summary = "版本 ${BuildConfig.VERSION_NAME}",
                        startAction = { PrefIcon(MiuixIcons.Info, com.kira.kiba.ui.common.KibaIconTint.CYAN) },
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }

    if (installResult != null) {
        KibaGlassDialog(
            show = true,
            title = if (installOk) "插件安装成功" else "插件安装失败",
            summary = installResult!!,
            onDismissRequest = { installResult = null },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = { installResult = null }, colors = ButtonDefaults.buttonColorsPrimary()) {
                    Text(text = "知道了")
                }
            }
        }
    }

    // 插件卸载确认：注销运行时实例并删除安装目录（插件启用态随目录一起消失）
    pendingDelete?.let { (id, name) ->
        KibaGlassDialog(
            show = true,
            title = "卸载插件",
            summary = "移除「$name」，其启用状态、激活信息与协议配置一并删除，不可撤销。",
            onDismissRequest = { pendingDelete = null },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = { pendingDelete = null })
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = {
                        runCatching {
                            com.kira.kiba.core.host.PluginLoader.uninstall(context, id)
                        }
                        pendingDelete = null
                        uninstallTick++
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = "卸载")
                }
            }
        }
    }

    if (showCoverClearConfirm) {
        KibaGlassDialog(
            show = true,
            title = "清理图片缓存",
            summary = "清空已缓存的歌曲封面与分享图（内存 + 磁盘），并删除 Agent 歌单不再引用的历史封面。" +
                "正在使用的歌单封面不受影响；清理后离线时封面需重新联网加载。",
            onDismissRequest = { showCoverClearConfirm = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = { showCoverClearConfirm = false })
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = {
                        showCoverClearConfirm = false
                        clearingCovers = true
                        scope.launch(Dispatchers.IO) {
                            val freed = CacheCleaner.clearImageCache(context)
                            withContext(Dispatchers.Main) {
                                clearingCovers = false
                                coverCacheMsg = if (freed > 0) {
                                    if (freed >= 1 shl 20) "已清理 ${freed shr 20} MB（离线封面需重新联网加载）"
                                    else "已清理 ${(freed shr 10).coerceAtLeast(1)} KB（离线封面需重新联网加载）"
                                } else {
                                    "缓存为空，无需清理"
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = "清理")
                }
            }
        }
    }

    if (showNetClearConfirm) {
        KibaGlassDialog(
            show = true,
            title = "清除网络缓存",
            summary = "清除 majdata 登录会话，以及内置浏览器的 Cookie、网页缓存与 DOM 存储。" +
                "网页预览、Agent 浏览、扫码导入的登录态会一并退出；不影响歌曲封面等离线缓存。",
            onDismissRequest = { showNetClearConfirm = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = { showNetClearConfirm = false })
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = {
                        showNetClearConfirm = false
                        clearingNet = true
                        scope.launch {
                            CacheCleaner.clearNetworkCache(context)
                            withContext(Dispatchers.Main) {
                                clearingNet = false
                                netCacheMsg = "已清除网络缓存（majdata 与网页登录态已退出，需重新登录）"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = "清除")
                }
            }
        }
    }

    if (showCoverSource) {
        CoverSourceDialog(
            current = coverSource,
            onDismiss = { showCoverSource = false },
            onConfirm = {
                coverSource = it
                SpUtil.setCoverSource(it)
                showCoverSource = false
            },
        )
    }
}

/**
 * 数据源说明文案（设置页下拉副标题）。
 *
 * **必须按游戏区分**：水鱼「只回 Best 30、当前版本 B20 会缺」是**中二专有**的限制，
 * 舞萌侧水鱼给的是完整成绩、而且是机台更新最成熟的通道。1.8.3 把这段文案共用给了
 * 两个下拉，导致舞萌用户看到莫名其妙的中二问题描述。
 */
private fun scoreSourceSummary(
    source: ScoreSource,
    lxnsBound: Boolean,
    game: GameType,
): String = when (source) {
    ScoreSource.WATER_FISH -> if (game == GameType.CHUNITHM) {
        "水鱼 · 中二只有账号密码通道，且只回 Best 30（当前版本 B20 会缺）"
    } else {
        "水鱼 · 完整成绩，机台更新链路最成熟（推荐）"
    }
    ScoreSource.LXNS -> when {
        !lxnsBound -> "落雪 · 尚未登录落雪账号，请到「账户」页的「落雪账户登录」"
        game == GameType.CHUNITHM -> "落雪 · 全量成绩 + 官方当前版本 B20"
        else -> "落雪 · 全量成绩（需先在落雪同步过一次，账号才会绑定玩家）"
    }
}

/** 自定义封面图床前缀编辑弹层。 */
@Composable
private fun CoverSourceDialog(
    current: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(current) }
    KibaGlassDialog(
        show = true,
        title = "自定义封面源",
        summary = "指定封面图床前缀，Kiba 会优先用「前缀 + 封面文件名」取图。" +
            "示例：https://your-mirror/maimai-mobile/img/Music/ 。留空则用内置候选链。",
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TextField(
                value = value,
                onValueChange = { value = it },
                label = "图床前缀",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = onDismiss)
                Spacer(Modifier.width(12.dp))
                Button(onClick = { onConfirm(value) }, colors = ButtonDefaults.buttonColorsPrimary()) {
                    Text(text = "保存")
                }
            }
        }
    }
}
