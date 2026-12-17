package com.kira.kiba.ui.songdetail

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.kira.kiba.R
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.SongDataEntity
import com.kira.kiba.core.share.ShareService
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.common.COVER_DARK_FOREGROUND
import com.kira.kiba.ui.common.COVER_LIGHT_LUMINANCE
import com.kira.kiba.ui.common.LocalPageIsTop
import com.kira.kiba.ui.common.coverCandidateUrls
import com.kira.kiba.ui.common.rememberCoverTint
import com.kira.kiba.ui.material.LocalAdvancedMaterialEnabled
import com.kira.kiba.ui.material.LocalTopBarActionMaterial
import com.kira.kiba.ui.material.MaterialFamily
import com.kira.kiba.ui.material.standardTopBarSkin
import com.kira.kiba.ui.material.liquid.LocalInLiquidTopBar
import com.kira.kiba.ui.navigation.KibaActionButton
import com.kira.kiba.ui.navigation.KibaBackAction
import com.kira.kiba.ui.navigation.LocalGlassTopAppBarBackdrop
import com.kira.kiba.ui.material.liquid.LiquidTopBarSkin
import com.kira.kiba.ui.material.liquid.LocalLiquidBackdrop
import com.kira.kiba.ui.navigation.useLiquidBar
import com.kira.kiba.ui.common.KibaMenuItem
import com.kira.kiba.ui.common.KibaTopBarMenu
import com.kira.kiba.ui.common.rememberGlassMenuAnchor
import com.kira.kiba.ui.common.kibaGlassMenuAnchor
import com.kira.kiba.ui.common.copyTextToClipboard
import com.kira.kiba.ui.navigation.LocalTopBarClearance
import com.kira.kiba.ui.share.rememberShareImageLauncher
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import com.kira.kiba.ui.material.glass.GlassTopAppBar
import com.kira.kiba.ui.material.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 歌曲详情页魔改顶栏（基于 miuix-glass GlassTopAppBar）：
 * - 展开态：封面原图铺满顶栏区域作背景（**不模糊、不暗化**，封面偏白时自动切黑字、
 *   偏暗时切白字）；大标题 = 歌名，小标题 = 艺术家；返回按钮沿用现有 glass 返回样式
 *   （未滚动裸图标、滚动后背板浮现）；actions = 收藏 star 按钮（代替原收藏开关）。
 * - 折叠：沿用现有 [ScrollBehavior] 折叠逻辑，折叠后立刻显示现有渐隐 TopBar 背板
 *   （封面背景与背板 band 共用同一 mask 时钟，此消彼长）。
 * - [GlassTopAppBar.background] 槽位为本页在 vendored miuix-glass 中新增的扩展。
 */
@Composable
fun SongDetailTopBarSlot(
    songId: Int,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
    /**
     * 返回按钮画成下箭头（收起语义）：本页是播放页、且**下一层是带迷你播放条的页面**
     * （返回 = 收起回那条播放条）时传 true；下一层没有播放条（如从详情页路由进入）
     * 保持默认 false，画常规左向返回箭头。
     */
    backAsDownArrow: Boolean = false,
    /**
     * 标题 / 副标题覆盖（非空时替换歌名 / 艺术家显示）。
     * 播放页的「播放列表面板」用：顶栏收窄后标题改「播放列表」、副标题改「当前播放: xxx」。
     */
    titleOverride: String? = null,
    subtitleOverride: String? = null,
    /**
     * 外部曲源封面候选链（Majdata 自制谱等，songId 为负数合成 id 时曲库查不到）。
     * 非空时封面背景 / 亮度探测全部走它，忽略曲库候选链。
     */
    externalCovers: List<String> = emptyList(),
    /** false = 隐藏收藏 star（外部曲源无本地收藏语义）。 */
    showFavorite: Boolean = true,
    /** false = 隐藏分享按钮（外部曲源没有本地详情图生成语义）。 */
    showShare: Boolean = true,
    /**
     * 程序化折叠（面板显示时强制收窄到收缩态，封面渐隐）。
     *
     * 播放页内容不挂 nestedScroll，顶栏原本永不折叠；这里用 Animatable 驱动
     * [TopAppBarState.heightOffset] 与 [TopAppBarState.contentOffset] 一起插值，
     * 与真实滚动走同一套 mask / 背板时钟，收窄与恢复都有非线性缓动
     * （快起慢收，与 Tab 切换同款贝塞尔）。
     */
    programCollapsed: Boolean = false,
) {
    // 播放列表面板态（仅歌曲播放页会传 true）强制暗色：面板态的顶栏 band、液态皮肤、
    // 按钮底板全都读 MiuixTheme.colorScheme（surface / isDark 分流），亮色主题下会
    // 渲染成亮色底板配白字——白字浮在亮 band 上读不出来。面板态给整个槽位换暗色
    // 配色，band / 皮肤 / 按钮 / 玻璃取色一次全暗，标题字色与状态栏的强制白色逻辑
    // （content 内 controlColor / slotLightBars）与本层完全同频。
    // 歌曲详情 / 集合页复用本 Slot 但 programCollapsed 恒 false，不受影响。
    //
    // ⚠️ MiuixTheme 必须**恒在**、只换 colors 实参——不能写成
    // `if (programCollapsed) MiuixTheme {...} else {...}`：分支切换会改变组合槽身份，
    // 丢弃 Content 里的 remember 状态（programCollapseArmed 被重置 → 收窄动画被
    // skip-first 逻辑永远跳过，面板态顶栏收不上来，AVD 实证）。
    val darkColors = remember { top.yukonga.miuix.kmp.theme.darkColorScheme() }
    MiuixTheme(
        colors = if (programCollapsed) darkColors else MiuixTheme.colorScheme,
    ) {
        SongDetailTopBarContent(
            songId = songId,
            scrollBehavior = scrollBehavior,
            onBack = onBack,
            backAsDownArrow = backAsDownArrow,
            titleOverride = titleOverride,
            subtitleOverride = subtitleOverride,
            externalCovers = externalCovers,
            showFavorite = showFavorite,
            showShare = showShare,
            programCollapsed = programCollapsed,
        )
    }
}

@Composable
private fun SongDetailTopBarContent(
    songId: Int,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
    backAsDownArrow: Boolean = false,
    titleOverride: String? = null,
    subtitleOverride: String? = null,
    externalCovers: List<String> = emptyList(),
    showFavorite: Boolean = true,
    showShare: Boolean = true,
    programCollapsed: Boolean = false,
) {
    val db = remember { AppDataBase.getInstance() }

    val song by produceState<SongDataEntity?>(initialValue = null, songId) {
        value = runCatching { db.songDao().getAllSongsList().firstOrNull { it.id == songId } }.getOrNull()
    }
    val current = song

    var favor by remember(songId) { mutableStateOf(SpUtil.isFavorite(songId.toString())) }

    // 封面亮度探测：加载首个命中的候选封面算平均亮度决定字色（白底→黑字，暗底→白字）。
    // 只负责取色，不做显示；显示走下方 TopBarCoverImage 候选链（Coil 自身状态驱动刷新）。
    val context = LocalContext.current
    // 封面候选链 URL（与列表 CoverFrame 同源同顺序 → 命中同一份缓存）；
    // 外部曲源（Majdata 等）直接用其封面直链，不查曲库。
    val candidates = remember(songId, current?.imageUrl, externalCovers) {
        externalCovers.takeIf { it.isNotEmpty() }
            ?: coverCandidateUrls(songId, current?.imageUrl ?: "")
    }
    val probe by produceState<CoverProbe?>(initialValue = null, songId, candidates) {
        for (url in candidates) {
            val bmp = runCatching {
                context.imageLoader.execute(
                    ImageRequest.Builder(context)
                        .data(url)
                        .allowHardware(false) // 要读像素算亮度，禁用 hardware bitmap
                        .build()
                ).drawable?.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap }
            }.getOrNull()
            if (bmp != null) {
                value = CoverProbe(bmp, averageLuminance(bmp))
                break
            }
        }
    }

    // 占位图：真封面到位前（含完全无封面图的歌曲）始终显示，本地资源同步解码。
    val placeholder = remember {
        runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.kiba_noimage)
        }.getOrNull()
    }
    val placeholderProbe = remember { placeholder?.let { CoverProbe(it, averageLuminance(it)) } }

    // 最终铺底的封面：真图优先，否则占位图（不因异步加载留空）。
    val probeValue = probe ?: placeholderProbe

    // 展开态高度：保证完整露出正方形封面（顶栏宽 ≈ 屏宽，高度 = 状态栏 + 屏宽）。
    // minExpansion = 屏宽 - 状态栏 - CollapsedHeight（collapsed 部分 BlurTopAppBar 自带）。
    val density = LocalDensity.current
    val screenWidthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.roundToPx()
    }
    val statusBarPx = WindowInsets.systemBars.getTop(density)
    val collapsedPx = with(density) { TopAppBarDefaults.CollapsedHeight.roundToPx() }
    val minExpansionPx = (screenWidthPx - statusBarPx - collapsedPx).coerceAtLeast(0)

    // 前景色与折叠进度同源：展开态按封面亮度取白字/黑字，折叠全程线性插值到系统
    // onSurface。旧版用 `contentOffset < 0` 判折叠，而官方 behavior 在顶栏折叠阶段
    // 独占滚动量、列表一帧都不滚，这个值恒为 0 —— 暗封面折成浅色蒙版后字仍是白的，
    // 浅底白字彻底读不出来。现在字色、按钮 tint、状态栏图标、液态按钮材质共用
    // 同一条 collapsedFraction，封面淡出多少就转过去多少。
    val themeOnSurface = MiuixTheme.colorScheme.onSurface
    val coverColor = when {
        probeValue == null -> themeOnSurface
        probeValue.luminance * COVER_DARKEN_FACTOR >= COVER_LIGHT_LUMINANCE -> COVER_DARK_FOREGROUND
        else -> Color.White
    }
    val tint = rememberCoverTint(
        scrollBehavior = scrollBehavior,
        coverColor = coverColor,
        systemColor = themeOnSurface,
        limitKey = minExpansionPx,
    )
    val onCoverColor by tint.color
    val systemAppearance by tint.systemAppearance
    val lightStatusBars by tint.lightStatusBars

    // 状态栏图标绑定按钮 / 标题的 onCoverColor：按钮白 → 图标白，按钮深 → 图标深，
    // 折叠中随插值同帧翻转。不再用独立的折叠进度阈值，否则会出现
    // 「按钮还偏白、状态栏图标已经变黑」的脱节。
    // 播放列表面板打开时（仅音乐播放页的顶栏控件）：强制暗色模式——
    // 白字 / 白图标 / 状态栏白图标。面板态顶栏是玻璃 band（封面已隐、面板偏暗），
    // 暗色控件最稳；顶栏**按钮的材质**仍按用户设定走（见下方 backdrop / bandBackdrop 拆分）。
    val controlColor = if (programCollapsed) Color.White else onCoverColor
    val slotLightBars = if (programCollapsed) false else lightStatusBars
    // 只有栈顶页才写状态栏（LocalPageIsTop）：push 子页时共享 topAppBarState 被
    // resetTopBar 归零，本页折叠派生链跟着变——若不拦住，转场中的旧页会重写状态栏、
    // 覆盖新页已按封面设置的值；转场结束卸载时也不再走"恢复主题默认"的 onDispose
    // （已删，恢复职责移交 KibaMainScreen 顶层兜底）——否则正是「进入歌曲播放页
    // 状态栏不随封面、收窄重新展开才恢复」的根因。
    val isPageTop = LocalPageIsTop.current
    val activity = remember { (context as? ContextWrapper).findActivity() }
    LaunchedEffect(activity, slotLightBars) {
        // 实时查询「我还是不是栈顶」：effect 因共享 topAppBarState 变化在转场中重启时，
        // 旧页必须读到失权并放弃写入，否则白字会覆盖顶层兜底刚写的主题默认色。
        if (!isPageTop()) return@LaunchedEffect
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
            ?: return@LaunchedEffect
        controller.isAppearanceLightStatusBars = slotLightBars
    }

    // ── 程序化折叠（播放列表面板）：不经过滚动，直接驱动折叠状态。
    // heightOffset 控制收窄量（负），contentOffset 同步置负驱动 collapsed（封面渐隐）
    // ——两者必须一起动，只写 heightOffset 时封面不消失、只写 contentOffset 时高度不变。
    // 结束值精确落在 0 / limit，避免恢复后残留半折叠的中间态。
    //
    // ⚠️ 首次组合必须跳过：本 Slot 同时被歌曲详情 / 集合页复用（programCollapsed
    // 恒 false）——如果不跳过，每次从子页返回（restoreTopBar 刚恢复折叠态）都会
    // 触发一次 animateTo(0) 展开动画，把恢复的塌缩状态强行展开：列表在中部、顶栏
    // 却徐徐展开，折叠中间态里缩窄态标题与展开态大标题同时半透明可见（双标题 ghost）。
    // 跳过首跑后，只有面板开合的**变化**才驱动动画（播放页行为不变）。
    var programCollapseArmed by remember { mutableStateOf(false) }
    LaunchedEffect(programCollapsed, scrollBehavior) {
        if (!programCollapseArmed) {
            programCollapseArmed = true
            return@LaunchedEffect
        }
        val st = scrollBehavior.state
        val limit = st.heightOffsetLimit
        if (limit >= 0f) return@LaunchedEffect // 材质关闭 / 未测量：没有可折叠的大标题
        val target = if (programCollapsed) 1f else 0f
        val current = (-st.heightOffset / limit).coerceIn(0f, 1f)
        androidx.compose.animation.core.Animatable(current)
            .animateTo(
                targetValue = target,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 380,
                    easing = PanelCollapseEasing,
                ),
            ) {
            st.heightOffset = limit * value
            st.contentOffset = -limit * value
        }
    }

    // 液态玻璃模式下：封面还在时按钮保持 miuix（裸图标压在封面上才对），
    // 折叠后顶栏变成一条玻璃带 → 按钮随之换成液态玻璃圆钮（见 KibaActionButton）。
    // 液态材质下：收缩态（封面消失）顶栏的玻璃底板换成液态玻璃（其余材质保持原 miuix 玻璃）
    val liquidSkin = useLiquidBar()
    // 折叠态顶栏真实高度（含副标题行，px）：液态皮肤底板用它对齐 miuix 骨架的底边
    var liquidSkinCollapsedPx by remember { mutableIntStateOf(0) }
    val liquidActions = // 混搭口径：顶栏按钮跟「标题栏按钮」区域材质
        LocalTopBarActionMaterial.current == MaterialFamily.LIQUID &&
        LocalAdvancedMaterialEnabled.current && systemAppearance

    // ── 右侧操作收敛为「更多」菜单（GlassTransformPopup）──
    // 收藏 / 复制歌名 / 分享三项原本各占一个顶栏按钮，改成一个「更多」按钮唤起的菜单；
    // 菜单项沿用原本的图标（实心/空心星、Copy、Share）。分享的生成/选路状态交给
    // rememberShareImageLauncher 承载（弹层就地渲染），菜单项 onClick 只管触发。
    var showActionMenu by remember { mutableStateOf(false) }
    val actionMenuAnchor = rememberGlassMenuAnchor()
    val shareTrigger = rememberShareImageLauncher(
        fileName = ShareService.defaultName("song_$songId"),
        build = { ShareService.buildSongPng(context, songId) },
    )
    val saveCoverScope = rememberCoroutineScope()
    // 保存封面曲绘：复用 UI 同款候选链与 Coil 缓存，取位图压 PNG 写相册。
    fun saveCover() {
        saveCoverScope.launch {
            val name = runCatching {
                ShareService.saveCoverToGallery(context, songId, candidates)
            }.getOrNull()
            Toast.makeText(
                context,
                if (name != null) "已保存曲绘：Pictures/Kiba/$name" else "曲绘保存失败：封面不可用",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val actionTitle = titleOverride ?: current?.title ?: ""
    val actionMenuItems = buildList {
        if (showFavorite) {
            add(
                KibaMenuItem(
                    text = if (favor) "取消收藏" else "收藏",
                    icon = if (favor) MiuixIcons.Unstar else MiuixIcons.Starred,
                ) {
                    favor = !favor
                    SpUtil.setFavorite(songId.toString(), favor)
                    showActionMenu = false
                },
            )
        }
        add(
            KibaMenuItem(text = "复制歌曲名", icon = MiuixIcons.Copy) {
                if (actionTitle.isNotBlank()) {
                    val ok = context.copyTextToClipboard(actionTitle, "歌名")
                    Toast.makeText(
                        context,
                        if (ok) "已复制歌名：$actionTitle" else "无法访问剪贴板",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                showActionMenu = false
            },
        )
        add(KibaMenuItem(text = "保存曲绘", icon = MiuixIcons.Image) {
            saveCover()
            showActionMenu = false
        })
        if (showShare) {
            add(KibaMenuItem(text = "分享", icon = MiuixIcons.Share) {
                shareTrigger()
                showActionMenu = false
            })
        }
    }

    Box {
        if (liquidSkin) {
            // 液态皮肤垫在最底层：收缩态封面淡出后由它接管顶栏底板
            LiquidTopBarSkin(
                backdrop = LocalLiquidBackdrop.current,
                scrollBehavior = scrollBehavior,
                fullRangeProgress = true,
                collapsedHeight = if (liquidSkinCollapsedPx > 0) {
                    with(LocalDensity.current) { liquidSkinCollapsedPx.toDp() }
                } else {
                    TopAppBarDefaults.CollapsedHeight
                },
            )
        }
        CompositionLocalProvider(LocalInLiquidTopBar provides liquidActions) {
        GlassTopAppBar(
            title = titleOverride ?: current?.title ?: "",
            largeTitle = titleOverride ?: current?.title ?: "",
            subtitle = subtitleOverride ?: current?.artist ?: "",
            titleColor = controlColor,
            largeTitleColor = controlColor,
            subtitleColor = controlColor.copy(alpha = 0.72f),
            // 按钮材质链：按「标题栏按钮」区域材质（松绑顶栏本体）——液态圆钮走
            // LocalInLiquidTopBar 不依赖此链，传 null；柔光按钮需 glass backdrop 取景，
            // 否则变实底白按钮。真·高级材质关闭时统一 null → 裸图标（与改动前一致）。
            backdrop = if (
                LocalTopBarActionMaterial.current == MaterialFamily.LIQUID ||
                !LocalAdvancedMaterialEnabled.current
            ) {
                null
            } else {
                LocalGlassTopAppBarBackdrop.current
            },
            // band 材质链：播放列表面板打开时**强制柔光玻璃+**——无视真·高级材质开关
            // 与设备评分（KibaMainScreen 已对 SongPlayer 页无条件提供取景层），
            // 即使液态皮肤在（面板态 soft band 画在液态皮肤之上接管底板）。
            // 面板关闭时 null → band 与按钮共用 backdrop，行为与改动前完全一致。
            // band 渐进模糊取景源独立于按钮材质：渐进模糊属于 band，不能被
            // 「液态按钮 → backdrop=null」连累（混搭「标题栏柔光 + 按钮液态」下
            // 渐进模糊会退化成只剩渐隐）。标题栏柔光（!liquidSkin，需渐进模糊）
            // 或播放面板态（强制柔光 band）都要给 band 独立取景源。
            bandBackdrop = LocalGlassTopAppBarBackdrop.current.takeIf { programCollapsed || !liquidSkin },
            progressiveBlur = !liquidSkin,
            bandBlurEnabled = !standardTopBarSkin(),
                visualContentOffset = { scrollBehavior.state.visualContentOffset },
            scrollBehavior = scrollBehavior,
            bandBrush = if (liquidSkin && !programCollapsed) {
                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            } else {
                GlassTopAppBarDefaults.bandBrush(MiuixTheme.colorScheme.surface)
            },
            navigationIcon = { KibaBackAction(onClick = onBack, tint = controlColor, down = backAsDownArrow) },
            actions = {
                // 收窄为单个「更多」按钮，展开显示原本的收藏 / 复制 / 分享三项。
                KibaActionButton(
                    onClick = { showActionMenu = true },
                    modifier = Modifier.kibaGlassMenuAnchor(actionMenuAnchor),
                ) {
                    Icon(
                        MiuixIcons.More,
                        contentDescription = "更多操作",
                        tint = controlColor,
                    )
                }
            },
            onCollapsedHeightPx = { liquidSkinCollapsedPx = it },
            background = {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 封面显示走候选链 SubcomposeAsyncImage：与列表 CoverFrame 同机制，
                    // 加载完成由 Coil 自身状态立刻刷新（无需任何滑动交互），且不触碰滚动状态。
                    // 列表加载过的封面直接命中内存/磁盘缓存，进入详情页秒显。
                    TopBarCoverImage(
                        candidates = candidates,
                        placeholder = placeholder,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // 统一压暗 15%（含占位图与加载中状态），保证白底封面上的白字也可读；
                    // 字色判定按 luminance × [COVER_DARKEN_FACTOR] 与此对齐。
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 1f - COVER_DARKEN_FACTOR)),
                    )
                }
            },
            minExpansionPx = minExpansionPx,
            // 展开态：歌名加粗，标题/副标题贴到顶栏底部（封面下部），距底边留空白
            largeTitleBottomAligned = true,
            largeTitleFontWeight = FontWeight.Bold,
            // 关闭大标题折叠模糊：模糊半径随折叠进度逐帧变化，首帧要创建
            // RenderEffect（shader 编译/分层分配），在滑动中正好撞上封面渐隐，
            // 表现成「渐隐替换瞬间卡一下再继续流畅」；标题本身有位移+渐隐，无需模糊。
            largeTitleBlurRadius = 0.dp,
        )
        }

        // 「更多」菜单：玻璃分支走 GlassTransformPopup（从按钮矩形形变展开），
        // 回落分支沿用 1dp TopEnd 锚点 + OverlayListPopup。决策收敛在 KibaTopBarMenu。
        KibaTopBarMenu(
            show = showActionMenu,
            onDismissRequest = { showActionMenu = false },
            anchor = actionMenuAnchor,
            items = actionMenuItems,
            fallback = {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = LocalTopBarClearance.current)
                        .size(1.dp),
                ) {
                    OverlayListPopup(
                        show = showActionMenu,
                        onDismissRequest = { showActionMenu = false },
                        popupPositionProvider = ListPopupDefaults.DropdownPositionProvider,
                    ) {
                        ListPopupColumn {
                            actionMenuItems.forEachIndexed { index, option ->
                                DropdownImpl(
                                    item = DropdownItem(
                                        text = option.text,
                                        icon = { m ->
                                            Icon(
                                                option.icon ?: MiuixIcons.More,
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = m,
                                            )
                                        },
                                    ),
                                    optionSize = actionMenuItems.size,
                                    isSelected = false,
                                    index = index,
                                    onSelectedIndexChange = { option.onClick() },
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

/** 封面统一压暗系数（黑色 15% 叠层）：字色判定与视觉压暗共用，保证一致。 */
private const val COVER_DARKEN_FACTOR = 0.85f

/**
 * 程序化折叠（播放列表面板开合）的缓动：快起慢收三次贝塞尔，与 Tab 切换
 * （KibaMainScreen 的 TabSwitchEasing）同款——非线性是定稿口径，线性会显得机械。
 */
private val PanelCollapseEasing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 0.85f, 0.16f, 1f)

/** 封面背景探测结果：位图（直接用于背景显示）+ 平均亮度（0~1）。 */
private data class CoverProbe(val bitmap: Bitmap, val luminance: Float)

/** 顶栏封面候选链：逐个尝试，任一成功即显示；全部失败落回占位图。
 *  与列表 [com.kira.kiba.ui.common.CoverFrame] 同机制（SubcomposeAsyncImage 的
 *  error slot 递归）——加载完成时 Coil 自身绘制状态失效立即重绘，无需父级重组，
 *  因此用户未滑动时图片到位也会立刻刷新，且完全不影响滚动操作。 */
@Composable
private fun TopBarCoverImage(
    candidates: List<String>,
    placeholder: Bitmap?,
    modifier: Modifier = Modifier,
) {
    TopBarCoverImage(candidates, index = 0, placeholder = placeholder, modifier = modifier)
}

@Composable
private fun TopBarCoverImage(
    candidates: List<String>,
    index: Int,
    placeholder: Bitmap?,
    modifier: Modifier = Modifier,
) {
    val url = candidates.getOrNull(index)
    if (url == null) {
        // 候选全失败（含完全无图歌曲）：本地占位图铺底
        if (placeholder != null) {
            Image(
                bitmap = placeholder.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier,
            )
        }
        return
    }
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        loading = {
            // 加载中先铺占位图（内存/磁盘缓存命中时 loading 一闪而过或根本不出现）
            if (placeholder != null) {
                Image(
                    bitmap = placeholder.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = modifier,
                )
            }
        },
        error = {
            TopBarCoverImage(candidates, index + 1, placeholder, modifier)
        },
        modifier = modifier,
    )
}

/** 沿 Context 链向上找宿主 Activity（Compose LocalContext 可能包着 ContextThemeWrapper）。 */
private tailrec fun ContextWrapper?.findActivity(): Activity? = when (this) {
    null -> null
    is Activity -> this
    else -> (baseContext as? ContextWrapper).findActivity()
}

/** 24×24 下采样平均亮度（忽略透明像素），用于白底封面切黑字。 */
private fun averageLuminance(src: Bitmap): Float {
    val small = Bitmap.createScaledBitmap(src, 24, 24, true)
    val px = IntArray(24 * 24)
    small.getPixels(px, 0, 24, 0, 0, 24, 24)
    var total = 0f
    var count = 0
    for (p in px) {
        val a = (p ushr 24) and 0xFF
        if (a < 128) continue
        val r = ((p shr 16) and 0xFF) / 255f
        val g = ((p shr 8) and 0xFF) / 255f
        val b = (p and 0xFF) / 255f
        total += 0.2126f * r + 0.7152f * g + 0.0722f * b
        count++
    }
    if (count == 0) return 0f
    return (total / count).coerceIn(0f, 1f)
}
