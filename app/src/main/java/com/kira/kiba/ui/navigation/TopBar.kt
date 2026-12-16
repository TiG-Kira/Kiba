package com.kira.kiba.ui.navigation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kira.kiba.core.model.GameType
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import com.kira.kiba.ui.material.LocalAdvancedMaterialEnabled
import com.kira.kiba.ui.material.SongTheme
import com.kira.kiba.ui.material.LocalTopBarActionMaterial
import com.kira.kiba.ui.material.LocalTopBarDialogMaterial
import com.kira.kiba.ui.material.MaterialFamily
import com.kira.kiba.ui.material.standardTopBarSkin
import com.kira.kiba.ui.material.liquid.LiquidBarHighlight
import com.kira.kiba.ui.material.liquid.LiquidBarShadow
import com.kira.kiba.ui.material.liquid.LiquidIconButton
import com.kira.kiba.ui.material.liquid.LiquidTopBarSkin
import com.kira.kiba.ui.material.liquid.LocalInLiquidTopBar
import com.kira.kiba.ui.material.liquid.LocalLiquidBackdrop
import com.kira.kiba.ui.material.liquid.liquidPillEffects
import com.kira.kiba.ui.material.glass.GlassTopAppBarDefaults
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassShape
import com.kira.kiba.ui.material.glass.GlassIconButton
import com.kira.kiba.ui.material.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.kira.kiba.ui.theme.KibaMotion

/**
 * 曲库国服主题激活时，顶栏图标 / 文字统一用的染色（白）。
 * null = 未激活，各图标回落自己的 onSurface 默认色。
 * 由 [KibaTopBar] 在读 [SongTheme.LocalActive] 后 provide 给 actions 与 GameSwitch。
 */
internal val LocalSongIconTint = staticCompositionLocalOf<Color?> { null }

/**
 * 当前顶栏本身是否要用液态玻璃实现。
 *
 * `LocalGlassTopAppBarBackdrop` 在 KibaMainScreen 里承担「顶栏材质可用」的**总开关**语义：
 * 真·高级材质关闭、或该页豁免（关于页）时都会被置为 null。液态玻璃直接复用它做闸门，
 * 保证两套材质的启用/豁免矩阵完全一致。
 */
@Composable
internal fun useLiquidBar(): Boolean =
    // 混搭口径：顶栏本体（含对话框等弹层控件）跟「标题栏和对话框」区域材质
    LocalTopBarDialogMaterial.current == MaterialFamily.LIQUID &&
        LocalGlassTopAppBarBackdrop.current != null &&
        LocalLiquidBackdrop.current != null

/**
 * Kiba 顶栏：按材质风格分派。
 * - 柔光玻璃+（默认）：原生 miuix-glass 的 [GlassTopAppBar]，backdrop 取自
 *   [LocalGlassTopAppBarBackdrop]（MainScreen 共享的 miuix-blur 取景层）；
 * - 液态玻璃：miuix-glass 骨架（backdrop 置 null 关掉其玻璃）+ [LiquidTopBarSkin] 皮肤
 *   （折叠时整块玻璃包住状态栏）+ 液态圆钮，采样 [LocalLiquidBackdrop]；
 * - 材质关闭 / 关于页豁免：两条路径都拿到 null backdrop，回落传统纯色顶栏。
 *
 * 大标题 + 滚动塌缩由 [scrollBehavior] 驱动，页面 LazyColumn 需挂 nestedScroll。
 */
@Composable
fun KibaTopBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    largeTitle: String = title,
    /** 展开态副标题（大标题下方一行）。折叠时随大标题一起淡出，位置由 miuix 自己管。 */
    subtitle: String = "",
    /**
     * 折叠态（小标题下方）那一行副标题，默认跟随 [subtitle]。
     *
     * ⚠️ 折叠行可见高度只有 56dp，副标题会被排在玻璃底板下沿之外 —— 内容滚上来时直接
     * 和它叠字（账户页实测，材质开着也救不了）。折叠态不想带副标题就传空串。
     */
    collapsedSubtitle: String = subtitle,
    navigationIcon: @Composable () -> Unit = {},
    /**
     * 展开态大标题行尾插槽（曲目页的「舞萌 / 中二」开关）。
     *
     * 与大标题**同一行**、垂直居中；折叠时随大标题的同一个 graphicsLayer 一起淡出 / 上移，
     * 展开时一起回来 —— 与文字折叠动画严格同频，不需要调用方再维护一套进度。
     * 传 null（默认）时大标题行与原生 miuix 完全一致。
     */
    titleTrailing: (@Composable () -> Unit)? = null,
    /**
     * 展开态最小额外高度（px）。0 = 只按大标题自然高度展开（默认，所有页面）。
     *
     * ⚠️ 它会把**折叠行程**推得比**可见展开量**更长，两者不等价：
     * `heightOffsetLimit = -(大标题块 + minExpansionPx)`，而可见展开量是
     * `max(大标题块, minExpansionPx)`。所以调用方不能用
     * `heightOffset / heightOffsetLimit` 当折叠进度 —— 撑过高的页面会停在 0.5 上下就
     * 再也推不动（实测：账户页传 72dp 时，完整折叠只对应 0.54）。
     * 需要「跟手进度」的页面要么别传值，要么自己按真实展开高度归一化。
     *
     * 当前没有页面传值：账户页曾用它撑高顶部留白，现在改成让右上角的方形头像
     * 吃满自然展开高度，不再额外加空白。
     */
    minExpansionPx: Int = 0,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // 顶栏本体材质（标题栏和对话框区域）：决定骨架是否走液态皮肤。
    val liquidBar = useLiquidBar()
    // 4.3.5 曲库国服主题：标题/副标题改白字、band 底版改主题色渐变，图标染色下发到按钮。
    // 仅曲库主列表页 localActive=true（MainScreen 按 tab 计算），其余页面恒 false。
    val songThemed = SongTheme.LocalActive.current
    val songTitleColor = if (songThemed) Color.White else MiuixTheme.colorScheme.onSurface
    val songSubtitleColor =
        if (songThemed) Color.White.copy(alpha = 0.82f) else MiuixTheme.colorScheme.onSurfaceVariantSummary
    val songBandBrush = if (songThemed) {
        Brush.verticalGradient(
            0.00f to SongTheme.Tint,
            0.45f to SongTheme.Tint,
            0.58f to SongTheme.Tint.copy(alpha = 0.82f),
            0.72f to SongTheme.Tint.copy(alpha = 0.58f),
            0.86f to SongTheme.Tint.copy(alpha = 0.34f),
            1.00f to SongTheme.Tint.copy(alpha = 0f),
        )
    } else {
        GlassTopAppBarDefaults.bandBrush(MiuixTheme.colorScheme.surface)
    }
    // 按钮材质（标题栏按钮区域）：独立于顶栏本体——松绑「按钮被标题栏绑死」。
    // 需要在两条骨架分支之外单独算出，混搭下「顶栏柔光 + 按钮液态」才不会漏。
    val liquidButtonMaterial =
        LocalTopBarActionMaterial.current == MaterialFamily.LIQUID &&
            LocalAdvancedMaterialEnabled.current &&
            LocalLiquidBackdrop.current != null
    // 按钮材质与 miuix 骨架的 `isContentScrolled` **同源**（contentOffset < 0）：
    // 内容没滚到顶栏下时按钮是裸图标，滚离原位即换成液态圆钮。
    //
    // 不能用 collapsedFraction：它的分母 heightOffsetLimit 是 TopAppBarState 的普通字段
    // （非 snapshot state），封面详情页的 limit 远大于列表页。从详情页返回时 limit 变小
    // 却不会广播失效，restoreTopBar 的同值补写也救不回来，这个 derivedStateOf 会永久
    // 卡在 false —— 表现成「返回后上一级按钮变回 miuix-glass 圆底」（用户实证）。
    // BlurTopAppBar 内部用 heightOffsetLimitVersion 修了自己的 smallTitleVisible，
    // 但那枚计数器是它的局部变量，外部读不到；contentOffset 是 snapshot state，
    // 页面切换恢复时一定触发重算，与骨架的 floating / 按钮底板严格同步。
    val liquidButtons by remember(scrollBehavior, liquidButtonMaterial) {
        derivedStateOf { liquidButtonMaterial && scrollBehavior.state.contentOffset < 0f }
    }
    if (liquidBar) {
        // 液态：miuix-glass 骨架（折叠逻辑 / 大标题左对齐 / 小标题居中 / 按钮槽）+
        // 液态皮肤（折叠时整块玻璃包住状态栏与标题栏、底部 28dp 圆角）+ 液态圆钮。
        // 骨架的 backdrop 传 null：miuix 自己的玻璃与按钮材质不渲染，band 笔刷透明化，
        // 内容之下只剩液态皮肤；KibaActionButton 经 LocalInLiquidTopBar 渲染为液态圆钮。
        CompositionLocalProvider(LocalSongIconTint provides if (songThemed) Color.White else null) {
        Box(modifier.fillMaxWidth()) {
            LiquidTopBarSkin(
                backdrop = LocalLiquidBackdrop.current,
                scrollBehavior = scrollBehavior,
                modifier = Modifier.matchParentSize(),
                songThemed = songThemed,
            )
            CompositionLocalProvider(LocalInLiquidTopBar provides liquidButtons) {
                GlassTopAppBar(
                    title = title,
                    largeTitle = largeTitle,
                    subtitle = subtitle,
                    smallSubtitle = collapsedSubtitle,
                    titleColor = songTitleColor,
                    largeTitleColor = songTitleColor,
                    subtitleColor = songSubtitleColor,
                    // 混搭「顶栏液态 + 按钮柔光」：按钮走柔光玻璃（需 glass backdrop 取景），
                    // 否则实底白按钮。band 靠透明 bandBrush + LiquidTopBarSkin 遮住，不渲染。
                    // 按钮液态时保持 null——液态圆钮采样 LocalLiquidBackdrop，不依赖此链。
                    backdrop = if (liquidButtons) null else LocalGlassTopAppBarBackdrop.current,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = navigationIcon,
                    largeTitleTrailing = titleTrailing,
                    actions = actions,
                    minExpansionPx = minExpansionPx,
                    bandBrush = Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Transparent),
                    ),
                    // 液态骨架的上缘渐隐蒙版也跟随主题色（band 本体仍交给液态皮肤绘制）。
                    bandTintColor = if (songThemed) SongTheme.Tint else null,
                )
            }
        }
        }
    } else {
        // 柔光骨架下按钮仍按「标题栏按钮」区域材质分派：混搭「顶栏柔光 + 按钮液态」时
        // liquidButtons 仍可为 true → KibaActionButton 渲染液态圆钮（采样 LocalLiquidBackdrop，
        // 与骨架的 miuix backdrop 是两套取景链，可并存）。真·高级材质关闭时
        // liquidButtonMaterial 必为 false，行为与改动前完全一致。
        // 标准 miuix 皮肤（混搭「标题栏和对话框」选 STANDARD）：顶栏 band 退化为纯渐隐
        // （关渐进模糊 + 高斯模糊），与标准状态栏观感匹配；按钮仍走 LocalInLiquidTopBar
        // 按「标题栏按钮」区域材质渲染柔光 / 液态——顶栏本体与按钮材质严格解耦。
        CompositionLocalProvider(LocalSongIconTint provides if (songThemed) Color.White else null) {
        CompositionLocalProvider(LocalInLiquidTopBar provides liquidButtons) {
            GlassTopAppBar(
                title = title,
                largeTitle = largeTitle,
                subtitle = subtitle,
                smallSubtitle = collapsedSubtitle,
                titleColor = songTitleColor,
                largeTitleColor = songTitleColor,
                subtitleColor = songSubtitleColor,
                modifier = modifier,
                backdrop = LocalGlassTopAppBarBackdrop.current,
                progressiveBlur = true,
                bandBlurEnabled = !standardTopBarSkin(),
                bandBrush = songBandBrush,
                // 柔光玻璃+（真高级材质）走 progressiveBlur 分支：其模糊底色默认取
                // surface(亮色=白)，必须显式覆盖，否则顶栏底板仍是白色。
                bandTintColor = if (songThemed) SongTheme.Tint else null,
                visualContentOffset = { scrollBehavior.state.visualContentOffset },
                scrollBehavior = scrollBehavior,
                navigationIcon = navigationIcon,
                largeTitleTrailing = titleTrailing,
                actions = actions,
                minExpansionPx = minExpansionPx,
            )
        }
        }
    }
}

/**
 * 顶栏动作按钮：材质**跟随所在的那块顶栏**，而不是跟随全局开关。
 *
 * [LocalInLiquidTopBar] 由两处置 true：
 * - [KibaTopBar] 的液态分支：内容滚离原位（contentOffset < 0，与 miuix 骨架同信号）后置 true；
 * - 歌曲详情 / 播放页 / 中二详情这些"封面大图 + 折叠"的顶栏，在**折叠之后**才置 true
 *   （封面还在时按钮必须是 miuix 的裸图标，压在封面上的玻璃圆钮很难看）。
 *
 * 这样同一颗按钮在展开态是 miuix 玻璃、折叠后自动变成液态圆钮，不需要调用方判断。
 */
@Composable
fun KibaActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalInLiquidTopBar.current) {
        LiquidIconButton(onClick = onClick, modifier = modifier, content = content)
    } else {
        val songTint = LocalSongIconTint.current
        if (songTint != null) {
            // 曲库国服主题：玻璃按钮底版改品红半透明，取景模糊 / 描边 / 投影材质照旧
            GlassIconButton(
                onClick = onClick,
                modifier = modifier,
                fill = SongTheme.Tint.copy(alpha = 0.62f),
            ) { content() }
        } else {
            GlassIconButton(onClick = onClick, modifier = modifier) { content() }
        }
    }
}

/** 顶栏返回按钮（glass 系，二级页面用）。[tint] 供封面背景等自定义底色场景切换字色。
 *  图标对齐 Termux Ultra 的 BackButton 口径：ChevronBackward · 24dp · onSurface。 */
@Composable
fun KibaBackAction(
    tint: Color = MiuixTheme.colorScheme.onSurface,
    /** true = 画成下箭头（收起语义）：播放页从迷你条展开时，返回动作是「收起」。 */
    down: Boolean = false,
    onClick: () -> Unit,
) {
    KibaActionButton(onClick = onClick) {
        Icon(
            MiuixIcons.ChevronBackward,
            contentDescription = if (down) "收起" else "返回",
            modifier = Modifier
                .size(24.dp)
                // ‹ 逆时针转 90° = ˅：同一枚字形，收起语义不引第二张图
                .rotate(if (down) -90f else 0f),
            tint = tint,
        )
    }
}

/** 顶栏搜索按钮（glass 系）。 */
@Composable
fun KibaSearchAction(onClick: () -> Unit) {
    val songTint = LocalSongIconTint.current
    KibaActionButton(onClick = onClick) {
        Icon(
            MiuixIcons.Search,
            contentDescription = "搜索",
            tint = songTint ?: MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 顶栏刷新按钮（glass 系）。 */
@Composable
fun KibaRefreshAction(onClick: () -> Unit) {
    KibaActionButton(onClick = onClick) {
        Icon(
            MiuixIcons.Refresh,
            contentDescription = "刷新",
            tint = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 顶栏排序 / 归类按钮（glass 系，曲目页用；舞萌与中二节奏都能排序）。 */
@Composable
fun KibaSortAction(onClick: () -> Unit) {
    val songTint = LocalSongIconTint.current
    KibaActionButton(onClick = onClick) {
        Icon(
            MiuixIcons.Sort,
            contentDescription = "排序与归类",
            tint = songTint ?: MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 顶栏「功能」按钮（glass 系，Kiba 对话页用；技能二级级联菜单入口）。
 *  [modifier] 供玻璃菜单锚点上报（Modifier.kibaGlassMenuAnchor）。 */
@Composable
fun KibaFunctionAction(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    KibaActionButton(onClick = onClick, modifier = modifier) {
        Icon(
            MiuixIcons.GridView,
            contentDescription = "功能",
            tint = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 顶栏「显示方式」按钮（glass 系，曲目归类分组子页用：列表 / 网格切换菜单入口）。
 *  [modifier] 供玻璃菜单锚点上报（Modifier.kibaGlassMenuAnchor）。 */
@Composable
fun KibaDisplayAction(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    KibaActionButton(onClick = onClick, modifier = modifier) {
        Icon(
            MiuixIcons.GridView,
            contentDescription = "显示方式",
            tint = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 游戏切换指示器底版的材质档位（跟随「标题栏按钮」区域材质）。 */
private enum class GameSwitchSurface { STANDARD, SOFT, LIQUID }

/**
 * 顶栏「舞萌 / 中二」游戏切换开关（2.4.0）。
 *
 * 设计约束（用户定稿）：
 * - 塞进顶栏大标题**同一行**，与大标题文字视觉平行（垂直居中对齐），不是标题下方的独立条；
 * - 收窄：总宽 88dp、高 28dp，两段等宽，只留「舞萌」「中二」四字；
 * - 折叠态隐藏由 miuix 大标题自己的 alpha 负责——本组件不监听滚动，挂在大标题行里即可同频。
 *
 * 选中位移用 spring（无回弹过冲），点按命中区是整段，重复点当前项不下发。
 *
 * ## [interactive] 为什么必须存在（2.4.10 修复）
 *
 * 折叠后大标题只是被 miuix **画成透明**，组件本身还在原位、两个 44dp 段各挂着一颗
 * `Modifier.clickable`。Compose 的命中测试在命中带 pointerInput 的节点后就不再往下探
 * （`clickable` 的 `sharePointerInputWithSiblings` 为 false），于是这颗**看不见**的开关
 * 会把同一区域顶栏按钮的点击整块吃掉 —— 表现成「折叠态所有按钮都点不动、展开就正常」。
 *
 * 视觉隐藏对命中链无效，所以折叠态必须干脆**不组合 clickable**：这块区域彻底不参与命中，
 * 事件穿透给下面的按钮。判定沿用顶栏自己的折叠信号，与按钮材质切换同频。
 *
 * @param interactive 是否接收点击；折叠态传 false（视觉隐藏由大标题 alpha 负责）
 *
 * ## 底版跟随按钮材质（v4.2.29）
 * 底版按「标题栏按钮」区域材质（[LocalTopBarActionMaterial]）分三档：
 * - 标准（含材质关闭）：纯色低透明底（原生 miuix 观感，改动前的样子）；
 * - 柔光玻璃+：miuix glass 取景胶囊（采样 [LocalGlassTopAppBarBackdrop]）；
 * - 液态玻璃：kyant `drawBackdrop` 胶囊（采样 [LocalLiquidBackdrop]）。
 * 与顶栏动作按钮（[KibaActionButton]）同口径：混搭下按钮区选什么材质，本指示器底版就
 * 跟着走，不跟随顶栏本体。滑块与文字画在底版之上，三档观感一致。
 */
@Composable
fun KibaGameSwitch(
    current: GameType,
    onSelect: (GameType) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val options = listOf(
        GameType.MAIMAI to "舞萌",
        GameType.CHUNITHM to "中二",
    )
    val selectedIndex = options.indexOfFirst { it.first == current }.coerceAtLeast(0)
    val segmentWidth = 44.dp
    val barHeight = 28.dp
    val inset = 2.dp
    val thumbOffset by animateDpAsState(
        targetValue = if (selectedIndex == 0) 0.dp else segmentWidth,
        animationSpec = KibaMotion.snapOr(spring(dampingRatio = 0.82f, stiffness = 460f)),
        label = "kibaGameSwitchThumb",
    )

    // ── 底版材质三档判定 ──
    // 按钮材质与顶栏本体解耦（同 KibaTopBar 的 liquidButtonMaterial 口径）：混搭下只看
    // 「标题栏按钮」区域材质，不看顶栏本体；真·高级材质关闭时按钮区回落 SOFT，因此还要
    // 叠加 LocalAdvancedMaterialEnabled 闸门——关闭时三档一律走标准纯色底。
    val actionMaterial = LocalTopBarActionMaterial.current
    val advancedEnabled = LocalAdvancedMaterialEnabled.current
    val liquidBackdrop = LocalLiquidBackdrop.current
    val glassBackdrop = LocalGlassTopAppBarBackdrop.current
    val surface = remember(actionMaterial, advancedEnabled, liquidBackdrop, glassBackdrop) {
        when {
            actionMaterial == MaterialFamily.LIQUID && advancedEnabled && liquidBackdrop != null ->
                GameSwitchSurface.LIQUID
            actionMaterial == MaterialFamily.SOFT && advancedEnabled && glassBackdrop != null ->
                GameSwitchSurface.SOFT
            else -> GameSwitchSurface.STANDARD
        }
    }

    // 胶囊外形（液态/柔光 effect lambda 一律 remember 恒定身份，避免 drawBackdrop 逐帧
    // 重录取景导致滚动细抖——与 LiquidIconButton 同纪律）。
    val capsule: () -> Shape = remember { { Capsule() } }
    val liquidEffects: BackdropEffectScope.() -> Unit = remember { { liquidPillEffects() } }
    val liquidHighlight = remember { { LiquidBarHighlight } }
    val liquidShadow = remember { { LiquidBarShadow } }
    // 4.3.5 曲库国服主题：文字转白、底版 / 滑块换品红（保留玻璃 / 液态折射质感）。
    val songThemed = LocalSongIconTint.current != null
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val liquidFill = remember(isDark, songThemed) {
        when {
            songThemed -> SongTheme.Tint.copy(alpha = 0.55f)
            isDark -> Color.White.copy(alpha = 0.10f)
            else -> Color(0xFFFAFAFA).copy(alpha = 0.55f)
        }
    }
    val onDrawLiquid: DrawScope.() -> Unit = remember(liquidFill) { { drawRect(liquidFill) } }
    // 4.3.9 国服主题：柔光档底版材质染成品红（换色不换质，三层 blend mode / blur 保留）。
    // 此前 SOFT 档直接用 buttonMaterial 未染色，柔光模式下选择器底版仍是白色，与同页
    // 顶栏按钮（GlassTopAppBar 内已染 material）观感不一致；LIQUID / STANDARD 档早已染色。
    val glassMaterial = GlassTopAppBarDefaults.buttonMaterial()
        .let { if (songThemed) SongTheme.tintedGlassMaterial(it, SongTheme.Tint) else it }
    val glassStroke = GlassTopAppBarDefaults.buttonStroke()

    Box(
        modifier = modifier
            // 宽度必须显式给：matchParentSize 的 Row 不参与尺寸计算，
            // 只靠滑块（44dp）撑宽会变成「只有半截」的胶囊（AVD 实测踩过）。
            .width(segmentWidth * 2)
            .height(barHeight)
            .then(
                when (surface) {
                    GameSwitchSurface.LIQUID -> Modifier.drawBackdrop(
                        backdrop = liquidBackdrop!!,
                        shape = capsule,
                        effects = liquidEffects,
                        highlight = liquidHighlight,
                        shadow = liquidShadow,
                        onDrawSurface = onDrawLiquid,
                    )
                    GameSwitchSurface.SOFT -> Modifier.glass(
                        backdrop = glassBackdrop!!,
                        shape = GlassShape(barHeight / 2),
                        style = GlassDefaults.Style,
                        alpha = 1f,
                        material = glassMaterial,
                        stroke = glassStroke,
                        enabled = true,
                        shading = false,
                    )
                    // 标准档必须自带 shape：外层 .clip() 排在底版之后，只裁剪它后面绘制的
                    // 内容，background 在其之前绘制、不被裁剪——不传 shape 会画成直角矩形。
                    // 液态/柔光档由 drawBackdrop / glass 自身 shape 裁剪，不受此顺序影响。
                    GameSwitchSurface.STANDARD -> Modifier.background(
                        color = if (songThemed) {
                            SongTheme.TintDeep.copy(alpha = 0.45f)
                        } else {
                            MiuixTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                        },
                        shape = RoundedCornerShape(barHeight / 2),
                    )
                },
            )
            .clip(RoundedCornerShape(barHeight / 2)),
    ) {
        // 选中滑块：主色调低饱和底，避免在浅色顶栏上过于跳
        Box(
            modifier = Modifier
                .offset(x = thumbOffset + inset, y = inset)
                .width(segmentWidth)
                .height(barHeight - inset * 2)
                .clip(RoundedCornerShape((barHeight - inset * 2) / 2))
                .background(
                    if (songThemed) SongTheme.Tint.copy(alpha = 0.78f)
                    else MiuixTheme.colorScheme.primary.copy(alpha = 0.18f),
                ),
        )
        Row(modifier = Modifier.matchParentSize()) {
            options.forEachIndexed { index, (type, label) ->
                val isSelected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                // 折叠态（interactive = false）**不组合 clickable**：仅靠 alpha 隐藏挡不住命中，
                // 见 KDoc。留下 clickable 会让这块透明区域继续吃掉顶栏按钮的点击。
                val tapModifier = if (interactive) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        if (type != current) onSelect(type)
                    }
                } else {
                    Modifier
                }
                Box(
                    modifier = Modifier
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .then(tapModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        color = if (songThemed) {
                            Color.White.copy(alpha = if (isSelected) 1f else 0.8f)
                        } else if (isSelected) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
