package com.kira.kiba.ui.me

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kira.kiba.ui.common.KibaButton
import com.kira.kiba.core.account.DivingFishAccount
import com.kira.kiba.core.account.LxnsAccount
import com.kira.kiba.core.account.RatingHistory
import com.kira.kiba.core.account.formatRatingValue
import com.kira.kiba.core.data.ChuniRecordSync
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.ScoreSource
import com.kira.kiba.core.utils.BrowserJump
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.common.ChuniRatingTag
import com.kira.kiba.ui.common.DxRatingTag
import com.kira.kiba.ui.common.RatingTrendCard
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.navigation.LocalHomeMiniPlayerInset
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.KibaStatRow
import com.kira.kiba.ui.common.KibaStatTile
import com.kira.kiba.ui.common.KibaStatusPill
import com.kira.kiba.ui.common.chuniRatingText
import com.kira.kiba.ui.common.kibaIconTint
import com.kira.kiba.ui.theme.KibaShapes
import com.kira.kiba.ui.theme.KibaType
import com.kira.kiba.ui.material.KibaGlassDialog
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「账户」页面 ArrowPreference 的左侧功能图标（彩色语义色：类型相近同色系，
 * 色板见 [com.kira.kiba.ui.common.KibaIconTint]）。
 */
@Composable
private fun PrefIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: com.kira.kiba.ui.common.KibaIconTint,
) {
    com.kira.kiba.ui.common.ColoredPrefIcon(icon = icon, tint = tint)
}

/**
 * 插件账户条目的左侧图标（按 entry.id 映射；null = 无图标）。
 *
 * [com.kira.kiba.core.host.AppExtensions.ExtEntry] 是跨 dex 契约 DTO，
 * **不加图标字段**（改构造器签名会让旧版本插件的 dex 二进制崩）——
 * 图标由宿主按 id 约定映射，Kiba Extra 的三个入口已覆盖；
 * 第三方插件未命中映射时退化为无图标（与 v3.6.5 及之前一致）。
 */
private fun extMeEntryIcon(
    id: String,
): Pair<androidx.compose.ui.graphics.vector.ImageVector, com.kira.kiba.ui.common.KibaIconTint>? =
    when (id) {
        "qr_info" -> MiuixIcons.Scan to com.kira.kiba.ui.common.KibaIconTint.GREEN
        "sync_upload" -> MiuixIcons.CloudFill to com.kira.kiba.ui.common.KibaIconTint.CYAN
        "advanced" -> MiuixIcons.Tune to com.kira.kiba.ui.common.KibaIconTint.ORANGE
        "keygen" -> MiuixIcons.Lock to com.kira.kiba.ui.common.KibaIconTint.BLUE
        // Kiba 比赛歌单（独立插件 kiba-contest）
        "contest_playlist" -> MiuixIcons.Playlist to com.kira.kiba.ui.common.KibaIconTint.PINK
        else -> null
    }

/**
 * 「账户」页面（原「我」页；miuix preference 规范 + miuix Card 分组包裹）：
 * - 置顶 [ArrowPreference]：已登录展示昵称 + DX Rating 段位徽章（官方色表），
 *   点击进 Best 50；未登录展示引导，点击进登录页；
 * - 查分器组：水鱼 / 落雪账户、机台更新、二维码导入（**仅舞萌**，中二不显示）、成绩查询，
 *   以及**合并后的退出登录**（弹层里按查分器多选，不再为每个源各挂一行）；
 * - 我的曲库：收藏；
 * - 工具箱：**单入口**，站外网站与本地小工具全部收进 [com.kira.kiba.ui.tools.ToolboxScreen]。
 *
 * 2.6.0 起「我」更名为「账户」：这页现在纯账户与工具属性，曲库浏览在「曲目」，
 * 听歌在「畅听」，不必再叫「我」。
 */
@Composable
fun MeScreen(
    scrollBehavior: ScrollBehavior,
    onOpenLogin: () -> Unit,
    onOpenLxnsLogin: () -> Unit,
    onOpenBest50: () -> Unit,
    onOpenScoreQuery: () -> Unit,
    onOpenPlateQuery: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenMachineUpdate: () -> Unit,
    onOpenQrImport: () -> Unit,
    onOpenToolbox: () -> Unit,
    onOpenChuniBest: () -> Unit,
    onOpenMajdata: () -> Unit,
) {
    val account by DivingFishAccount.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 当前游戏（曲目页分段开关写入 SpUtil；进入本页时重新读取，切 Tab 会重组所以总能拿到新值）
    var gameType by remember { mutableStateOf(SpUtil.getGameType()) }
    val isChunithm = gameType == GameType.CHUNITHM

    // ── 中二成绩同步状态（本地缓存值以同步状态为 key 读取，同步完成后自动刷新展示）──
    val chuniSyncState by ChuniRecordSync.state.collectAsState()
    val chuniSyncing = chuniSyncState is ChuniRecordSync.SyncState.Syncing
    val chuniError = (chuniSyncState as? ChuniRecordSync.SyncState.Failed)?.message
    // 同步成功但账号无任何中二成绩（best 为空数组）——不是错误，需单独文案
    val chuniNoData = (chuniSyncState as? ChuniRecordSync.SyncState.Done)?.empty == true
    val chuniJwtPresent = remember { SpUtil.getDivingFishJwt().isNotBlank() }
    // 数据源就绪判定：落雪看登录凭据（OAuth 或个人 API Key），水鱼看各自凭据
    val lxnsState by LxnsAccount.state.collectAsState()
    val lxnsBound = lxnsState.bound
    val lxnsName = lxnsState.name
    val lxnsOauth = lxnsState.oauth
    // 数据源响应式：切源后本页立刻跟着变（源标签 / 引导文案 / 分支判定），
    // 不能停留在进入页面那一刻读到的旧值（否则切到落雪源还显示「水鱼源」）。
    val maimaiSource by SpUtil.maimaiSourceFlow.collectAsState()
    val chuniSource by SpUtil.chuniSourceFlow.collectAsState()
    val chuniReady = remember(chuniSource, chuniJwtPresent) {
        if (chuniSource == ScoreSource.LXNS) LxnsAccount.isBound() else chuniJwtPresent
    }
    val chuniRating = remember(chuniSyncState) { ChuniRecordSync.getLocalRating() }
    // 昵称搬到顶栏大标题了（MeTopBarSlot 自己读），本页不再需要
    val chuniRecordCount = remember(chuniSyncState) { ChuniRecordSync.getLocalRecordCount() }

    // 进中二「账户」页自动同步一次（本进程内仅一次；顶栏手动刷新不受限）
    LaunchedEffect(isChunithm, account.bound, chuniReady) {
        if (isChunithm && chuniReady && ChuniRecordSync.shouldAutoRefresh()) {
            // 应用级作用域触发：LaunchedEffect 是 UI 作用域，离开页面即取消，
            // 会把同步掐死在半路（Syncing 永卡「正在同步中二成绩…」）
            ChuniRecordSync.refreshAsync()
        }
    }

    // ── 退出登录（合并入口）：弹层里按查分器多选 ──
    var showLogoutDialog by remember { mutableStateOf(false) }
    var logoutWaterFish by remember { mutableStateOf(false) }
    var logoutLxns by remember { mutableStateOf(false) }
    var logoutMachine by remember { mutableStateOf(false) }
    // 直连源生效中（插件扩展源；版本号 collect 触发重组，切源 / 登录态变化都会推新）
    val directVersion by com.kira.kiba.core.host.AppExtensions.directAccountVersion.collectAsState()
    val directActive = remember(directVersion, maimaiSource) {
        com.kira.kiba.core.host.AppExtensions.activeExtraSource(GameType.MAIMAI) != null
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
            // 主页迷你播放条常驻（正在播放即可）：底部垫高随 MainScreen 统一动画过渡
            // —— 那一段在底栏收窄态归零（迷你条下沉进导航行），切换逐帧同步、不跳空。
            contentPadding = pageContentPadding(
                bottomExtra = 16.dp + LocalHomeMiniPlayerInset.current,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 置顶：Rating 主视觉 ──
            // 4.0 改版：昵称与登录态仍由顶栏承载，这里不再是一行 preference，
            // 而是一张**主视觉卡**——大数字 Rating + 两个分池指标 + 一个主按钮。
            // 未登录时同一个骨架降级展示（数值占位「—」），不换布局，避免进出登录态跳版。
            item(key = "rating") {
                if (isChunithm) {
                    // 中二 Rating = (非当前版本 TOP30 + 当前版本 TOP20) / 50，
                    // 所以两个分池展示的是**平均 ra**（总和除下去才是 rating）。
                    val b30 = remember(chuniSyncState) { SpUtil.getChuniNonCurrentAvg() }
                    val b20 = remember(chuniSyncState) { SpUtil.getChuniCurrentAvg() }
                    val hasData = chuniRecordCount > 0
                    // 中二用户段位（CLASS 体系，落雪 class_emblem → 文字），按当前源取
                    val chuniCourseRank = remember(chuniSource, chuniSyncState) {
                        SpUtil.getChuniCourseRank(chuniSource)
                    }
                    RatingHeroCard(
                        eyebrow = "CHUNITHM RATING",
                        value = if (chuniRating > 0.0) chuniRatingText(chuniRating) else "—",
                        hint = when {
                            !chuniReady && chuniSource == ScoreSource.LXNS -> "未登录落雪账户"
                            !chuniReady -> "中二节奏仅支持水鱼账号密码登录"
                            chuniSyncing -> "正在同步成绩"
                            chuniError != null -> chuniError!!
                            chuniNoData -> "该账号暂无中二节奏成绩"
                            hasData -> "本地已缓存 $chuniRecordCount 条成绩"
                            else -> "尚未同步成绩"
                        },
                        sourceLabel = if (chuniSource == ScoreSource.LXNS) "落雪" else "水鱼",
                        accent = kibaIconTint(KibaIconTint.PINK),
                        accent2 = kibaIconTint(KibaIconTint.ORANGE),
                        statLabel1 = "Best 30 均 ra",
                        statValue1 = if (hasData) formatRatingValue(GameType.CHUNITHM, b30) else "—",
                        statLabel2 = "Best 20 均 ra",
                        statValue2 = if (hasData) formatRatingValue(GameType.CHUNITHM, b20) else "—",
                        ctaText = when {
                            !chuniReady && chuniSource == ScoreSource.LXNS -> "登录落雪账户"
                            !chuniReady -> "登录水鱼账户"
                            hasData -> "查看 Best 50"
                            else -> "同步成绩"
                        },
                        onCta = {
                            when {
                                !chuniReady && chuniSource == ScoreSource.LXNS -> onOpenLxnsLogin()
                                !chuniReady -> onOpenLogin()
                                hasData -> onOpenChuniBest()
                                else -> ChuniRecordSync.refreshAsync()
                            }
                        },
                        subBadge = chuniCourseRank.ifBlank { null },
                    )
                } else {
                    // 舞萌 Best 50 = 旧曲 35 + 新曲 15，Rating 就是两段 ra 之和
                    val best = remember(account.bound, account.recordCount, account.rating) {
                        if (account.bound) DivingFishAccount.best50() else DivingFishAccount.Best50()
                    }
                    // 用户当前段位：按当前 maimai 数据源取对应 SP 缓存（水鱼/落雪各自口径）
                    val courseRank = remember(maimaiSource, account.recordCount) {
                        SpUtil.getMaimaiCourseRank(maimaiSource)
                    }
                    RatingHeroCard(
                        eyebrow = "DX RATING",
                        value = if (account.bound) account.rating.toString() else "—",
                        hint = when {
                            // 舞萌侧选了落雪但没登录：别把人往水鱼登录页带
                            !account.bound && maimaiSource == ScoreSource.LXNS -> "未登录落雪账户"
                            !account.bound -> "登录后可读取 Best 50 与推分空间"
                            account.loading -> "正在获取成绩"
                            account.error != null -> account.error!!
                            else -> "本地已缓存 ${account.recordCount} 条成绩"
                        },
                        sourceLabel = if (maimaiSource == ScoreSource.LXNS) "落雪" else "水鱼",
                        accent = kibaIconTint(KibaIconTint.BLUE),
                        accent2 = kibaIconTint(KibaIconTint.PURPLE),
                        statLabel1 = "Best 35",
                        statValue1 = if (account.bound) "${best.oldRa}" else "—",
                        statLabel2 = "Best 15",
                        statValue2 = if (account.bound) "${best.newRa}" else "—",
                        ctaText = when {
                            account.bound -> "查看 Best 50"
                            maimaiSource == ScoreSource.LXNS -> "登录落雪账户"
                            else -> "登录水鱼账户"
                        },
                        onCta = {
                            when {
                                account.bound -> onOpenBest50()
                                maimaiSource == ScoreSource.LXNS -> onOpenLxnsLogin()
                                else -> onOpenLogin()
                            }
                        },
                        // 已登录：官方 DX 评分贴纸直接占大数字的位置（与 40sp 数字等高）。
                        // 4.3.3：段位徽章改到贴纸右侧同一行，按可用宽度自适应缩放：
                        // 素材 380×160 的横向艺术字，基准 88dp，窄屏按剩余空间收窄
                        // （BoxWithConstraints 的 maxWidth 已随 dpi/屏宽换算为 dp），最小 52dp
                        // 保可读；无段位则贴纸独占。徽章用 CenterVertically 与贴纸中线对齐。
                        tag = if (account.bound && account.rating > 0) {
                            {
                                BoxWithConstraints {
                                    val hasRank = courseRank > 0
                                    val gap = 6.dp
                                    // 贴纸 204dp + 徽章基准 88dp；窄屏先收徽章（下限 52dp），
                                    // 再让贴纸轻微收缩，保证两者合计不超过可用宽度。
                                    val badgeWidth = if (hasRank) {
                                        val room = maxWidth - 204.dp - gap
                                        when {
                                            room >= 88.dp -> 88.dp
                                            room >= 52.dp -> room
                                            else -> 52.dp
                                        }
                                    } else 0.dp
                                    val tagWidth = if (hasRank) {
                                        (maxWidth - badgeWidth - gap).coerceAtMost(204.dp)
                                    } else {
                                        204.dp.coerceAtMost(maxWidth)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        DxRatingTag(rating = account.rating, width = tagWidth)
                                        if (hasRank) {
                                            Spacer(Modifier.width(gap))
                                            com.kira.kiba.ui.common.CourseRankBadge(
                                                rank = courseRank,
                                                name = com.kira.kiba.core.model.CourseRank.name(courseRank),
                                                width = badgeWidth,
                                            )
                                        }
                                    }
                                }
                            }
                        } else null,
                    )
                }
            }

            // ── Rating 历史曲线：跟随**当前游戏 + 当前数据源** ──
            // 水鱼与落雪是两套口径，中二又是另一套公式，所以四条曲线各自独立记录；
            // 这里只画用户当下正在用的那一条，避免「切了源曲线突然跳变」的困惑。
            item(key = "rating_trend") {
                val trendGame = if (isChunithm) GameType.CHUNITHM else GameType.MAIMAI
                val trendSource = if (isChunithm) chuniSource else maimaiSource
                // 机台直连源走独立桶（maimai:direct）——与水鱼 / 落雪口径互不相干
                val history = if (directActive && trendGame == GameType.MAIMAI) {
                    com.kira.kiba.core.account.RatingHistory.entriesByKey("maimai:direct")
                } else {
                    RatingHistory.entries(trendGame, trendSource)
                }.collectAsState()
                val sourceLabel = when {
                    directActive && trendGame == GameType.MAIMAI -> "机台"
                    else -> trendSource.shortLabel
                }
                if (history.value.isNotEmpty()) {
                    RatingTrendCard(
                        title = if (isChunithm) "中二 Rating 变化" else "Rating 变化",
                        entries = history.value.takeLast(10),
                        subtitle = "${sourceLabel}源 · 共 ${history.value.size} 次更新",
                        valueText = { formatRatingValue(trendGame, it) },
                    )
                }
            }

            item(key = "checker_title") {
                SectionTitle(
                    text = "数据源",
                    trailing = if (isChunithm) chuniSource.shortLabel else maimaiSource.shortLabel,
                )
            }

            item(key = "checker_card") {
                KibaPanel {
                    // 查分器组只保留**当前游戏所选数据源**的那一套入口：
                    // 选了水鱼就没必要把「落雪账户登录」摆出来（反之亦然），
                    // 免得用户在两个源之间反复怀疑自己点错了。唯一的例外是「退出登录」——
                    // 另一个源可能还挂着凭据，必须留个地方退。
                    val src = if (isChunithm) chuniSource else maimaiSource
                    // 本地扩展宿主：扩展源生效时遮蔽常规源的登录 / 更新入口（无扩展时恒 false）
                    val extMasked = com.kira.kiba.core.host.AppExtensions.regularSourceMasked(
                        if (isChunithm) GameType.CHUNITHM else GameType.MAIMAI
                    )
                    if (src == ScoreSource.WATER_FISH && !extMasked) {
                        ArrowPreference(
                            // 水鱼卡只看**水鱼凭据**：落雪源下 account.bound / account.nickname /
                            // account.rating 会被落雪数据覆盖，若直接读 account 就会把落雪账户
                            // 显示成「当前水鱼账户」。这里固定读水鱼自己的持久化身份。
                            title = "水鱼账户",
                            summary = if (account.dfLoggedIn) {
                                "已登录：${SpUtil.getDivingFishOAuthNickname().ifBlank { "水鱼用户" }}" +
                                    " · Rating ${SpUtil.getDivingFishRating()}"
                            } else {
                                "未登录 · 账号密码"
                            },
                            startAction = { PrefIcon(MiuixIcons.Lock, com.kira.kiba.ui.common.KibaIconTint.BLUE) },
                            onClick = onOpenLogin,
                        )
                    }
                    if (src == ScoreSource.LXNS && !extMasked) {
                        ArrowPreference(
                            title = "落雪账户",
                            summary = if (lxnsBound) {
                                "已登录：${lxnsName.ifBlank { "落雪玩家" }}" +
                                    " · ${if (lxnsOauth) "账号授权" else "个人 API 密钥"}"
                            } else {
                                "未登录 · 账号授权或个人 API 密钥"
                            },
                            startAction = { PrefIcon(MiuixIcons.CloudFill, com.kira.kiba.ui.common.KibaIconTint.CYAN) },
                            onClick = onOpenLxnsLogin,
                        )
                    }
                    // ── 查分器工具（2.3.0 起从设置页整组迁到这里：登录态与工具入口同一屏）──
                    if (!extMasked) {
                        ArrowPreference(
                            title = "机台成绩更新",
                            summary = if (src == ScoreSource.LXNS) {
                                "机台网络抓包，解析后上传落雪"
                            } else {
                                "机台网络抓包，解析后上传水鱼"
                            },
                            startAction = { PrefIcon(MiuixIcons.Update, com.kira.kiba.ui.common.KibaIconTint.GREEN) },
                            onClick = onOpenMachineUpdate,
                        )
                    }                    // 二维码导入是**舞萌 + 水鱼**专用通道（官方登录二维码 + 水鱼导入令牌）：
                    // 中二节奏既没有对应二维码体系、也没有水鱼导入通道，切到中二时整行隐藏；
                    // 数据源选落雪时同理 —— 落雪走官方服务端解析，这条路的终点是水鱼。
                    // 插件启用期间同样隐藏：插件「更新查分器」已是同能力入口，
                    // 双入口并存只会让用户困惑（v3.7.3 起）。
                    val pluginActive = com.kira.kiba.core.host.AppExtensions.pluginInfos().any {
                        com.kira.kiba.core.host.AppExtensions.pluginEnabled(it.id)
                    }
                    if (!isChunithm && src == ScoreSource.WATER_FISH && !extMasked && !pluginActive) {
                        ArrowPreference(
                            title = "二维码导入成绩",
                            summary = "官方登录二维码导入，无需 VPN",
                            startAction = { PrefIcon(MiuixIcons.Scan, com.kira.kiba.ui.common.KibaIconTint.GREEN) },
                            onClick = onOpenQrImport,
                        )
                    }
                    if (src == ScoreSource.LXNS && !extMasked) {
                        // 落雪官方的同步方式是「代理同步」：把 WLAN 代理指向他们的服务器，
                        // 由落雪代抓。它和本 App 的本地 VPN 抢同一块网络接管，只能二选一，
                        // 所以这里只做备选入口 —— App 内抓包走不通时用户还有路可走。
                        ArrowPreference(
                            title = "落雪官方同步",
                            summary = "WLAN 代理至 proxy.maimai.lxns.net:8080，与本地 VPN 互斥",
                            startAction = { PrefIcon(MiuixIcons.CloudFill, com.kira.kiba.ui.common.KibaIconTint.CYAN) },
                            onClick = { BrowserJump.openUrl(context, LxnsAccount.SYNC_URL) },
                        )
                    }
                    // ── 本地扩展宿主条目：扩展注册后追加在查分器组尾部（无扩展时为空）──
                    val extGame = if (isChunithm) GameType.CHUNITHM else GameType.MAIMAI
                    com.kira.kiba.core.host.AppExtensions.meEntries(extGame).forEach { entry ->
                        val icon = extMeEntryIcon(entry.id)
                        ArrowPreference(
                            title = entry.title,
                            summary = entry.summary,
                            enabled = entry.enabled,
                            startAction = if (icon != null) {
                                { PrefIcon(icon.first, icon.second) }
                            } else null,
                            onClick = { com.kira.kiba.core.host.AppExtensions.onMeEntry(extGame, entry.id) },
                        )
                    }
                    if (!isChunithm) {
                        ArrowPreference(
                            title = "成绩查询",
                            summary = "全量成绩的筛选、排序与网格视图",
                            startAction = { PrefIcon(MiuixIcons.Notes, com.kira.kiba.ui.common.KibaIconTint.BLUE) },
                            onClick = onOpenScoreQuery,
                        )
                        // 名牌进度：各版本极/将/神/舞舞总进度 + 霸者（旧框），EasyMai 牌子进度同源
                        ArrowPreference(
                            title = "名牌进度",
                            summary = "极 / 将 / 神 / 舞舞各版本进度与霸者",
                            startAction = { PrefIcon(MiuixIcons.Album, com.kira.kiba.ui.common.KibaIconTint.ORANGE) },
                            onClick = onOpenPlateQuery,
                        )
                    }
                    // ── 退出登录（水鱼 / 落雪 / 机台直连合并成一个入口）──
                    // 两行分开挂的做法在只登一边时信息量尚可，两边都登录后就是两块「退出」，
                    // 用户得先判断点哪个。合并成一次弹层、勾选要退的账户，一眼看清。
                    if (account.dfLoggedIn || lxnsBound || directActive) {
                        ArrowPreference(
                            title = "退出登录",
                            summary = buildString {
                                val logged = buildList {
                                    if (directActive) add("机台")
                                    if (account.dfLoggedIn) add("水鱼")
                                    if (lxnsBound) add("落雪")
                                }
                                append("已登录：")
                                append(logged.joinToString(" / "))
                            },
                            startAction = { PrefIcon(MiuixIcons.Unlock, com.kira.kiba.ui.common.KibaIconTint.RED) },
                            onClick = {
                                // 默认全选「已登录的那几项」，用户取消勾选即可保留
                                logoutMachine = directActive
                                logoutWaterFish = account.dfLoggedIn
                                logoutLxns = lxnsBound
                                showLogoutDialog = true
                            },
                        )
                    }
                }
            }

            item(key = "fav_title") { SectionTitle("曲库") }

            item(key = "fav_card") {
                KibaPanel {
                    ArrowPreference(
                        title = "我的收藏",
                        summary = "已标记收藏的曲目",
                        startAction = { PrefIcon(MiuixIcons.Favorites, com.kira.kiba.ui.common.KibaIconTint.PINK) },
                        onClick = onOpenFavorites,
                    )
                }
            }

            // ── 工具箱：单入口（站外网站 + 本地小工具都收进子页面）──
            item(key = "toolbox_title") { SectionTitle("工具") }

            item(key = "toolbox_card") {
                KibaPanel {
                    ArrowPreference(
                        title = "其它工具",
                        summary = "站外入口与本地计算工具",
                        startAction = { PrefIcon(MiuixIcons.Tune, com.kira.kiba.ui.common.KibaIconTint.ORANGE) },
                        onClick = onOpenToolbox,
                    )
                    // Majdata 自制谱：舞萌限定入口（自制谱社区 majdata.net，浏览无需登录；
                    // 登录仅用于个人主页与上传记录展示）。放在工具箱组而非工具箱页面里。
                    ArrowPreference(
                        title = "Majdata 自制谱",
                        summary = if (com.kira.kiba.core.majdata.MajdataClient.isLoggedIn()) {
                            "已登录：${com.kira.kiba.core.majdata.MajdataClient.currentUsername()}"
                        } else {
                            "自制谱社区的浏览与搜索"
                        },
                        startAction = { PrefIcon(MiuixIcons.Music, com.kira.kiba.ui.common.KibaIconTint.BLUE) },
                        onClick = onOpenMajdata,
                    )
                    // 插件工具类入口（Kiba Extra 高级选项 / Keygen 等）：与查分器组分离，
                    // 经 core-host 的 toolboxEntries 挂接点聚合（无插件注册时为空）。
                    val toolboxGame = if (isChunithm) GameType.CHUNITHM else GameType.MAIMAI
                    com.kira.kiba.core.host.AppExtensions.toolboxEntries(toolboxGame).forEach { entry ->
                        val icon = extMeEntryIcon(entry.id)
                        ArrowPreference(
                            title = entry.title,
                            summary = entry.summary,
                            enabled = entry.enabled,
                            startAction = if (icon != null) {
                                { PrefIcon(icon.first, icon.second) }
                            } else null,
                            onClick = {
                                com.kira.kiba.core.host.AppExtensions.onToolboxEntry(toolboxGame, entry.id)
                            },
                        )
                    }
                }
            }
        }
    }

    // ── 退出登录弹层：按查分器多选 ──
    if (showLogoutDialog) {
        val nothingSelected = !logoutWaterFish && !logoutLxns && !logoutMachine
        KibaGlassDialog(
            show = true,
            title = "退出登录",
            summary = "勾选要退出的账户。仅清除本机凭据与账号缓存，已同步的成绩与收藏不受影响。",
            onDismissRequest = { showLogoutDialog = false },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (directActive) {
                    LogoutChoiceRow(
                        label = "机台账户（直连）",
                        detail = if (logoutMachine) {
                            "发送登出请求并清除本机凭据，本地成绩保留"
                        } else {
                            "保留机台登录"
                        },
                        checked = logoutMachine,
                        onToggle = { logoutMachine = !logoutMachine },
                    )
                }
                if (account.dfLoggedIn) {
                    LogoutChoiceRow(
                        label = "水鱼查分器",
                        detail = if (logoutWaterFish) {
                            "清除登录凭据与本机水鱼成绩缓存"
                        } else {
                            "保留水鱼登录"
                        },
                        checked = logoutWaterFish,
                        onToggle = { logoutWaterFish = !logoutWaterFish },
                    )
                }
                if (lxnsBound) {
                    LogoutChoiceRow(
                        label = "落雪查分器",
                        detail = if (logoutLxns) {
                            "清除登录凭据，本地成绩保留"
                        } else {
                            "保留落雪登录"
                        },
                        checked = logoutLxns,
                        onToggle = { logoutLxns = !logoutLxns },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(text = "取消", onClick = { showLogoutDialog = false })
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "确认退出",
                        enabled = !nothingSelected,
                        onClick = {
                            if (logoutMachine) {
                                showLogoutDialog = false
                                // 机台真实登出（服务器侧会话结束）；回调可能来自子线程，
                                // 切主线程弹提示。本地查分器数据由插件保留，不受影响。
                                com.kira.kiba.core.host.AppExtensions.requestDirectLogout(
                                    GameType.MAIMAI,
                                ) { err ->
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        android.widget.Toast.makeText(
                                            context,
                                            err ?: "机台账户已退出登录",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                            if (logoutWaterFish) DivingFishAccount.unbind()
                            if (logoutLxns) LxnsAccount.logout()
                            if (!logoutMachine) showLogoutDialog = false
                        },
                    )
                }
            }
        }
    }
}

/**
 * 退出登录弹层里的单个查分器选项：整行可点，右侧方框勾选态。
 *
 * 用自绘方框而不是 SwitchPreference：这里语义是「选中要处理的对象」而非「开关某项功能」，
 * 且弹层里 miuix preference 的左右内边距会把行挤得很窄。
 */
@Composable
private fun LogoutChoiceRow(
    label: String,
    detail: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    if (checked) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = MiuixIcons.Ok,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Rating 主视觉卡（4.0）。
 *
 * 三个分池共用同一套骨架：眉标 + 数据源胶囊 → 大数字 Rating（+ 官方段位徽章）→
 * 一行状态说明 → 两个分池指标 → 主按钮。未登录时只是数值变「—」，布局不变，
 * 这样登录前后不会跳版。
 *
 * 渐变底用**强调色低透明度**叠在页面底色上（不写死白/黑），跟随主题与动态取色；
 * 大数字用 onSurface 而不是 onPrimary——背景是淡色 wash，亮字在浅色主题下会糊。
 */
@Composable
private fun RatingHeroCard(
    eyebrow: String,
    value: String,
    hint: String,
    sourceLabel: String,
    accent: Color,
    accent2: Color,
    statLabel1: String,
    statValue1: String,
    statLabel2: String,
    statValue2: String,
    ctaText: String,
    onCta: () -> Unit,
    // 主视觉位：非空时顶替大数字的位置（舞萌 DX 用官方评分贴纸，中二不用）
    tag: (@Composable () -> Unit)? = null,
    // 眉标行附加徽标（中二段位 CLASS 文字；不影响大数字 Rating 展示）
    subBadge: String? = null,
) {
    val dimmed = value == "—"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KibaShapes.hero)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.20f), accent2.copy(alpha = 0.05f)),
                ),
            ),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = eyebrow,
                    style = KibaType.eyebrow,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.weight(1f))
                if (!subBadge.isNullOrBlank()) {
                    KibaStatusPill(text = subBadge, color = accent2, filled = false)
                    Spacer(Modifier.width(6.dp))
                }
                KibaStatusPill(text = "${sourceLabel}源", color = accent, filled = true)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                if (tag != null) {
                    // 官方评分贴纸直接站大数字的位置：贴图底部与文字基线平齐，
                    // 不再显示裸数字（眉标 DX RATING 已说明这一栏是什么）
                    tag()
                } else {
                    Text(
                        text = value,
                        // 未登录时的占位短横用小一号字阶：40sp 的破折号在视觉上就是一根黑杠
                        style = if (dimmed) {
                            KibaType.display.copy(fontSize = 30.sp, lineHeight = 34.sp)
                        } else {
                            KibaType.display
                        },
                        color = if (dimmed) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f)
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Rating",
                        style = KibaType.caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(bottom = 7.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = hint,
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            KibaStatRow {
                KibaStatTile(
                    label = statLabel1,
                    value = statValue1,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                KibaStatTile(
                    label = statLabel2,
                    value = statValue2,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            Spacer(Modifier.height(14.dp))
            KibaButton(
                onClick = onCta,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(text = ctaText)
            }
        }
    }
}
