// 迷你条 ↔ 全屏播放页的连续变形容器（Apple Music 式上拖展开/下拉收回）。
// 交互规格参考 Apple Music 安卓版：player_peek_height=0（全屏 sheet 无 peek 残留）、
// 松手按位置+速度双阈值落点、面板始终以最终布局整体上滑（封面/控件不做位移插值，
// 由「面板从迷你条顶沿长出」的裁切产生展开感）。

package com.kira.kiba.ui.songplayer

import android.os.Build
import android.util.Log
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import com.kira.kiba.core.playback.SongPlaybackController
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.util.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.roundToInt
import com.kira.kiba.ui.navigation.LocalSystemNavBarBottom
import com.kira.kiba.ui.navigation.LocalTopBarClearance
import com.kira.kiba.ui.songdetail.SongDetailTopBarSlot
import com.kira.kiba.ui.theme.KibaMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.layerBackdrop as liquidLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberLiquidLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.shapes.RoundedRectangle
import com.kira.kiba.ui.material.liquid.LiquidBarHighlight
import com.kira.kiba.ui.material.liquid.LiquidBarShadow
import com.kira.kiba.ui.material.liquid.LocalLiquidBackdrop
import com.kira.kiba.ui.material.liquid.liquidBarEffects
import com.kira.kiba.ui.material.SongTheme
import com.kira.kiba.ui.navigation.LocalGlassTopAppBarBackdrop
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 展开进度状态机：0 = 收起（迷你条），1 = 全屏播放页。
 *
 * 拖动期位移直接写入同步快照状态 [dragValue]（每帧必达，跟手零丢帧），上负号
 * 修正 Compose 的拖拽方向（上拖为展开）；越过 0/1 边界不硬钳，由橡皮筋阻尼渲染
 * （Apple Music 式过冲）。松手 [settle] 把视觉值 snap 进 [progress] 后按位置 +
 * 速度双阈值选落点 spring 收尾——上甩直开、下甩直收、静止松手看行程过半，
 * 甩动初速度原样带进 spring（AM 手感：动能不丢）。
 */
class PlayerSheetState(private val scope: CoroutineScope) {

    /** 0..1 展开进度（0 收起 / 1 全开）。动画期（非拖动）的唯一真值。 */
    val progress = Animatable(0f)

    /**
     * 面板行程：迷你条顶沿 → 屏幕顶沿的像素距离。
     * 由 KibaMainScreen 用迷你条实测位置注入（0 = 尚未测量，拖拽前必有真实值）。
     */
    var travelPx: Float = 0f

    /**
     * 迷你条实测高度（px）：卡片展开的初始矩形 = [travelPx, travelPx + barHeightPx]，
     * 卡片底沿由此向下压到屏幕底。兜底值由 KibaMainScreen 注入。
     */
    var barHeightPx: Float = 0f

    /**
     * 迷你条实测宽度（px）：卡片展开的**初始宽度**与迷你条对齐，随进度逐渐
     * 扩到全屏宽（0 = 尚未测量，回落全宽起跳）。由 KibaMainScreen 注入。
     */
    var barWidthPx: Float = 0f

    /** 覆盖层实测高度（px）：卡片内内容按全屏测量的基准。由 overlay 根注入。 */
    var screenPx: Float by mutableFloatStateOf(0f)

    /** 覆盖层实测宽度（px）：内容按全屏测量的宽度基准。由 overlay 根注入。 */
    var screenW: Float by mutableFloatStateOf(0f)

    /** 拖动期的同步进度（快照状态，逐帧重组渲染）。 */
    var dragValue by mutableFloatStateOf(0f)
        private set

    /** 是否处于手指拖动中。 */
    var dragging by mutableStateOf(false)
        private set

    /** 渲染用的有效进度：拖动期取快照值（含 AM 式橡皮筋过冲），其余取动画值。 */
    val effectiveProgress: Float
        get() = when {
            dragging -> when {
                dragValue > 1f -> 1f + rubber(dragValue - 1f)
                dragValue < 0f -> -rubber(-dragValue)
                else -> dragValue
            }
            else -> progress.value
        }

    /** 是否应该参与组合（收尾动画播完才卸载，避免半路消失）。 */
    val composed: Boolean
        get() = progress.value.coerceIn(0f, 1f) > 0.0001f || dragging || dragValue > 0.0001f

    /** 落点意图（供 BackHandler 等外部判断）：目标为全开。 */
    val openingOrOpen: Boolean get() = progress.targetValue >= 1f

    private var dragJob: Job? = null

    private fun animateTo(target: Float) {
        dragging = false
        dragJob?.cancel()
        dragJob = scope.launch {
            progress.animateTo(target, spring(dampingRatio = 0.88f, stiffness = 380f))
            // 动画收尾必须清掉拖拽快照，composed 才能在塌缩后正确归位卸载
            //（否则残留一条面板顶边在屏幕底部）；被 dragBy 打断时走 cancel，
            // 不会执行到这里，快照已由 dragBy 重新初始化
            dragValue = 0f
        }
    }

    /** AM 式橡皮筋：越界量越大阻力越大，视觉过冲上限约 0.12 进度。 */
    private fun rubber(x: Float): Float = x / (x + 0.35f) * 0.12f

    /**
     * 手指拖动：deltaPx 上负下正（Compose 常规），上拖（负）为展开 → 取负累加。
     * 不做钳制：越界量交由 [effectiveProgress] 橡皮筋渲染（Apple Music 过冲阻尼）。
     */
    fun dragBy(deltaPx: Float) {
        if (travelPx <= 0f) return
        // 打断进行中的收尾动画：动画中途再抓住面板，以手指为准
        dragJob?.cancel()
        if (!dragging) {
            dragging = true
            dragValue = progress.value
        }
        dragValue -= deltaPx / travelPx
    }

    /** 松手落点：速度优先（甩动），静止则看行程是否过半；甩动动能带进 spring。 */
    fun settle(velocityPxPerSec: Float) {
        if (!dragging) return
        val display = effectiveProgress
        val from = dragValue.coerceIn(0f, 1f)
        val v = velocityPxPerSec / travelPx
        val target = when {
            v < -0.9f -> 1f
            v > 0.9f -> 0f
            else -> if (from >= 0.5f) 1f else 0f
        }
        Log.d("PlayerSheet", "settle velPx=$velocityPxPerSec v=$v raw=$dragValue display=$display from=$from target=$target")
        dragJob?.cancel()
        dragJob = scope.launch {
            // 从视觉位置（含橡皮筋过冲）起跳，避免松手瞬间跳变
            progress.snapTo(display)
            dragging = false
            progress.animateTo(
                target,
                spring(dampingRatio = 0.88f, stiffness = 380f),
                initialVelocity = v,
            )
            // 同 animateTo：收尾后清快照，塌缩才能正确卸载（被 dragBy 打断则不执行）
            dragValue = 0f
        }
    }

    /**
     * 点按迷你条展开：**线性匀速**推进（非弹簧曲线），模拟手指匀速上拖的进入
     * 手感——拖拽是 1:1 跟手的恒速位移，点按路径用同速率的补间对齐观感。
     * 时长按主行动画档位缩放；收起仍走 [collapse] 的弹簧（松手落点语义不变）。
     */
    fun openLinear() {
        dragging = false
        dragJob?.cancel()
        dragJob = scope.launch {
            progress.snapTo(progress.value.coerceIn(0f, 1f))
            progress.animateTo(1f, tween(KibaMotion.millis(340), easing = LinearEasing))
            // 同 animateTo：收尾清快照，塌缩才能正确卸载
            dragValue = 0f
        }
    }

    fun open() = animateTo(1f)

    fun collapse() = animateTo(0f)
}

/**
 * 全屏播放页 sheet：AM 式「卡片从迷你条矩形原位双向生长」。
 *
 * - 卡片初始矩形 = 迷你条原位（travelPx..travelPx+barHeightPx）；上拖时**顶沿向上**
 *   冲向屏幕顶、**底沿向下**压过底栏直达屏幕底（AM 录屏实测几何）。
 * - 底部导航栏 + 迷你条由 KibaMainScreen 随同一进度向下平移沉出屏幕（透过
 *   玻璃卡片可见其下沉，与 AM 观感一致）。
 * - 内容 = 最终布局的整屏播放页，按全屏尺寸测量、被卡片窗口裁切；内容随卡片顶沿
 *   上移（封面骑在卡片上部），顶栏槽仅在接近全开时淡入（AM：拖拽中不出顶栏）。
 * - 几何全部在 measure 相位读取状态（Modifier.layout），拖拽逐帧重测量不触发重组。
 * - 液态玻璃（AM++ 同源管线）：卡片本体 = layerBackdrop 采样 + blur + 折射着色器
 *   （glassPanel，与迷你条同款材质轮廓 24dp——迷你条 48dp 高时即胶囊观感），
 *   内容随进度淡入，落位时完全覆盖玻璃层，最终观感不变。
 */
@Composable
fun PlayerSheetOverlay(
    state: PlayerSheetState,
    systemNavBarsHeight: androidx.compose.ui.unit.Dp,
    /** 导航栏区域是否液态玻璃（混搭口径）：决定迷你条镜像与卡片展开质感的渲染口径。 */
    miniLiquid: Boolean = false,
    /** 任一区域是否液态：决定顶栏液态按钮 / 液态皮肤取景层是否注册（与外层 anyLiquid 同口径）。 */
    sheetAnyLiquid: Boolean = false,
    modifier: Modifier = Modifier,
    /** 柔光玻璃卡片质感取的主屏取景层（miuix），拉伸期透出底层主屏内容。 */
    backdrop: Backdrop? = null,
    /** 液态玻璃卡片质感取的主屏取景层（kyant）；非空且 [miniLiquid] 时卡片走液态质感。 */
    liquidCardBackdrop: com.kyant.backdrop.Backdrop? = null,
    /** 4.3.13 曲库国服主题：sheet 展开期卡片底染品红，与迷你条无缝衔接；落位后玻璃层撤掉自动恢复。 */
    songThemed: Boolean = false,
) {
    if (!state.composed) return

    // sheet 独立取景层：录制播放页自身内容（黑底 + 封面），供顶栏按钮 / band / 液态皮肤
    // 采样——此前顶栏沿用外层主屏取景层，采到白色曲库页，导致按钮底板显亮（误判为没
    // 继承暗色）。注册在内容节点、采样在兄弟顶栏槽，避免「祖先取样画进子树」的
    // RenderNode 成环（历史 SIGSEGV 坑，见 KibaMainScreen 取景层宿主注释）。
    val sheetGlassBackdrop = rememberLayerBackdrop()
    val sheetLiquidBackdrop = rememberLiquidLayerBackdrop()

    // ── 预测性返回（专门适配）：sheet 全开时接管系统返回手势。
    // 本覆盖层组合在 Scaffold 之后（组合顺序最末）→ 优先级高于路由级预测性返回：
    // 手势进度映射到整段行程驱动面板跟手下移，松手提交收起；取消则按当前位置
    // 落点（未过半弹回全开）。sheet 未开时本 handler 不启用，返回照常走路由返回。
    PredictiveBackHandler(enabled = state.openingOrOpen) { events ->
        try {
            var lastProgress = 0f
            events.collect { event ->
                val delta = (event.progress - lastProgress) * state.travelPx
                lastProgress = event.progress
                if (delta > 0f) state.dragBy(delta)
            }
            // 手势完成 → 收起
            state.collapse()
        } catch (_: CancellationException) {
            // 手势取消 → 按当前位置落点（settle 的双阈值：未过半弹回全开）
            state.settle(0f)
        }
    }
    val density = LocalDensity.current
    val playingState by SongPlaybackController.state.collectAsState()
    val songId = playingState.track?.songId
    // 播放列表面板：与路由播放页同口径（KibaMainScreen SongPlayer 分支）——
    // 点「播放列表」按钮时顶栏程序化收窄（封面渐隐）、标题改「播放列表」、
    // 副标题改「当前播放: 曲名」；状态进程级单例，两棵子树天然同步。
    val queuePanelVisible by SongPlayerPanelState.queueVisible.collectAsState()
    var headerPx by remember { mutableIntStateOf(0) }
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    // sheet 顶栏槽专用 ScrollBehavior：独立于页面顶栏（共享实例时页面/历史滚动的
    // 折叠状态会把槽高中途压矮，内容 clearance 跟着跳变），独立实例恒为展开态
    val sheetScrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val sheetShape = remember { GlassShape(24.dp) }
    // 材质/描边按主题记忆（与迷你条同口径：对象身份变化会把玻璃拖进重录）
    // 4.3.13 曲库国服主题：展开期卡片玻璃底染品红，与迷你条无缝衔接；落位后玻璃层
    // 整体撤掉（sheetFullyOpen），播放页黑底接管，观感不变。
    val sheetMaterial = remember(isDark, songThemed) {
        val base = GlassMaterials.puredThinGlass(isDark)
        if (songThemed) SongTheme.tintedGlassMaterial(base, SongTheme.Tint) else base
    }
    val sheetStroke = remember(isDark) { GlassEdgeStrokes.forTheme(isDark) }

    // 设备屏幕圆角（API 31+ 系统回报；拿不到时回落卡片基准 24dp）。
    // 卡片圆角随生长进度从底栏圆角 24dp 平滑过渡到设备圆角——落位时四角贴合
    // 屏幕物理圆角，上滑过程不再出现「小圆角卡片突然扩满圆角屏幕」的突兀切换。
    val view = LocalView.current
    val deviceCornerDp = remember {
        // radius 是 Int px：显式按 Int 兜底（混入 Float 会把类型推成
        // Number & Comparable<*> 星投影，后续除法报错）
        val radiusPx: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                android.view.RoundedCorner.POSITION_TOP_LEFT,
                android.view.RoundedCorner.POSITION_TOP_RIGHT,
                android.view.RoundedCorner.POSITION_BOTTOM_LEFT,
                android.view.RoundedCorner.POSITION_BOTTOM_RIGHT,
            ).mapNotNull { view.rootWindowInsets?.getRoundedCorner(it)?.radius }.minOrNull() ?: 0
        } else {
            0
        }
        if (radiusPx > 0) (radiusPx / view.resources.displayMetrics.density).dp else 24.dp
    }

    // 液态玻璃卡片的形体 / 效果 lambda 一律 remember：kyant drawBackdrop 的节点元素
    // 按 lambda 身份判等，每次重组新建会触发整套取景重录（滚动细抖，见 LiquidGlassPill）。
    // 玻璃层圆角必须与卡片本体同源——始终跟随设备圆角，绝不能写死固定值：
    //  - 原用 Capsule()：圆角恒为 min(宽,高)/2，展开后卡片接近全屏 → 被裁成「巨大椭圆」、
    //    左右露灰底（仅液态档可见；miuix 档用固定 GlassShape 故无此问题）。
    //  - 与外层 graphicsLayer 同口径做 lerp(迷你条胶囊圆角 → deviceCornerDp)：起跳吻合
    //    迷你条、展开全程不成椭圆，终态 p=1 严格贴合设备物理圆角（用户明确要求跟随）。
    //  - 用 kyant RoundedRectangle 而非 Compose RoundedCornerShape：透镜 shader 要从形状取角半径。
    val liquidCardShape: () -> androidx.compose.ui.graphics.Shape = remember {
        {
            val p = state.effectiveProgress.coerceIn(0f, 1f)
            val miniCorner = with(density) { (state.barHeightPx / 2f).toDp() }.coerceAtLeast(24.dp)
            RoundedRectangle(lerp(miniCorner, deviceCornerDp, p))
        }
    }
    val liquidCardEffects: BackdropEffectScope.() -> Unit = remember { { liquidBarEffects() } }
    val liquidCardHighlight = remember { { LiquidBarHighlight } }
    val liquidCardShadow = remember { { LiquidBarShadow } }
    // 液态卡片的表面色：跟随主题（亮/暗），与液态迷你条同口径——拉伸期透出的是
    // 底层主屏内容经 vibrancy+blur+lens 的质感，而不是一层不透明纯白。
    val liquidCardSurfaceTint = remember(isDark, songThemed) {
        when {
            songThemed -> SongTheme.Tint.copy(alpha = 0.34f)
            isDark -> Color(0xFF121212).copy(alpha = 0.40f)
            else -> Color(0xFFFAFAFA).copy(alpha = 0.40f)
        }
    }
    val liquidCardOnDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
        remember(liquidCardSurfaceTint) { { drawRect(liquidCardSurfaceTint) } }
    // 完全落位（展开动画收尾、非拖拽）即撤掉玻璃框体：glassPanel 的描边 / 边缘光 /
    // 阴影画在卡片最外圈，内容层盖不住——落位后四周残留一圈上拖控件时代的「柔光玻璃边」。
    //
    // v4.2.10 修正（miuix 档边缘残留）：旧判定用 `progress>=0.999 && !dragging &&
    // dragValue<=0.0001`，但 settle()/animateTo() 里 dragValue 清零发生在
    // `progress.animateTo(...)` **结束之后**——spring 收尾瞬间 progress 已到 1、
    // dragValue 仍是拖拽残留（>0.0001），旧判定在这一帧漏判为 false，玻璃框体继续
    // 挂在卡片外圈不肯撤。改用**视觉进度 effectiveProgress** 为准并去掉脆弱的
    // dragValue 归零条件：拖拽中（dragging=true）保留玻璃维持跟手质感，松手落位
    // （effectiveProgress>=0.99）即移除。此时内容 alpha≈0.99、黑底座≈0.98，玻璃
    // 层撤掉无跳变；derivedStateOf 跨阈值才重组，逐帧不触发；收起后整体卸载自恢复。
    val sheetFullyOpen by remember {
        derivedStateOf { state.effectiveProgress >= 0.99f && !state.dragging }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged {
                state.screenPx = it.height.toFloat()
                state.screenW = it.width.toFloat()
            },
    ) {
        // 面板外露背景：随进度压暗聚焦（配合材质本色底板收轻到 0.32，避免
        // 展开过程整体过暗），点击收起
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (state.effectiveProgress * 0.32f).coerceIn(0f, 1f) }
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures { state.collapse() }
                },
        )

        // 生长中的卡片：外层节点全屏，负责把卡片放到 y=顶沿；卡片链按卡片尺寸测量
        //（graphicsLayer 层尺寸=卡片 → 圆角裁切真实生效）；内容在卡片内再按全屏
        // 约束测量（最终布局不随窗口变形），越出卡片底沿的部分被裁掉。
        // 宽度：初始与迷你条对齐（barWidthPx），随进度逐渐扩满全屏——起跳时卡片
        // 恰好罩住迷你条本体，而不是一条全宽纸片压在迷你条上。
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val p = state.effectiveProgress.coerceIn(0f, 1f)
                    val scr = constraints.maxHeight
                    val fullW = constraints.maxWidth
                    val top = (state.travelPx * (1f - p)).roundToInt().coerceAtLeast(0)
                    val barBottom = state.travelPx + state.barHeightPx
                    val bottom = (barBottom + (scr - barBottom) * p).roundToInt()
                        .coerceAtLeast(top + 1)
                    val barW = if (state.barWidthPx > 0f) {
                        state.barWidthPx.roundToInt().coerceIn(1, fullW)
                    } else {
                        fullW
                    }
                    val cardW = lerp(barW.toFloat(), fullW.toFloat(), p).roundToInt()
                        .coerceAtLeast(1)
                    // 卡片链（背景/裁切/内容容器）按卡片尺寸测量，再定位到顶沿居中
                    val placeable = measurable.measure(
                        Constraints(
                            minWidth = cardW,
                            maxWidth = cardW,
                            minHeight = bottom - top,
                            maxHeight = bottom - top,
                        ),
                    )
                    layout(fullW, scr) {
                        placeable.placeRelative((fullW - cardW) / 2, top)
                    }
                }
                .graphicsLayer {
                    // 圆角起跳值 = 迷你条**胶囊圆角**（实测高度一半：柔光 58dp→29dp、
                    // 液态 64dp→32dp），必须逐像素吻合——写死 24dp 会让起跳瞬间卡片
                    // 四角比迷你条方一圈，「一圈方角一下露馅」（用户实证）。随展开
                    // 过渡到设备屏幕物理圆角，收起动画反向自动回到胶囊。
                    // draw/layer 相位逐帧读快照更新，零重组。
                    val p = state.effectiveProgress.coerceIn(0f, 1f)
                    val miniCorner = with(density) { (state.barHeightPx / 2f).toDp() }
                        .coerceAtLeast(24.dp)
                    shape = RoundedCornerShape(lerp(miniCorner, deviceCornerDp, p))
                    clip = true
                }
                // 卡片展开期的玻璃质感：拉伸时呈现跟「导航栏材质」一致的模糊 /
                // 折射，而不是一层纯白背景。采样源必须是**主屏**取景层（透过卡片
                // 看到底层曲库页，AM 玻璃卡片的观感），且主屏 backdrop 注册在 Scaffold
                // 内容层、与本卡片是兄弟节点——不会形成「祖先取样画进子树」的成环。
                // 绝不能用 sheet 自己的取景层（它在卡片子树内，祖先采样必成环 SIGSEGV）。
                // 落位后（sheetFullyOpen）玻璃层整体撤掉，内容黑底接管，终态观感不变。
                .then(
                    if (!sheetFullyOpen) {
                        if (miniLiquid && liquidCardBackdrop != null) {
                            // 液态档：kyant drawBackdrop + vibrancy+blur+lens 色散，
                            // 与液态迷你条完全同源的厚玻璃质感。
                            Modifier.drawBackdrop(
                                backdrop = liquidCardBackdrop,
                                shape = liquidCardShape,
                                effects = liquidCardEffects,
                                highlight = liquidCardHighlight,
                                shadow = liquidCardShadow,
                                onDrawSurface = liquidCardOnDraw,
                            )
                        } else if (backdrop != null) {
                            // 柔光档：miuix glassPanel，puredThinGlass 自带本色底，
                            // 不再叠不透明纯色 background（那会盖住模糊质感变纯白）。
                            Modifier.glassPanel(
                                backdrop = backdrop,
                                shape = sheetShape,
                                style = GlassDefaults.Style,
                                material = sheetMaterial,
                                stroke = sheetStroke,
                                shadow = GlassShadows.Float,
                                shading = false,
                            )
                        } else {
                            // 双取景层都缺（理论不会发生）：半透明本色兜底，仍保留质感余地。
                            // 4.3.13 曲库国服主题：兜底色也染品红。
                            Modifier.background(
                                if (songThemed) SongTheme.Tint.copy(alpha = 0.34f)
                                else MiuixTheme.colorScheme.background.copy(alpha = 0.85f)
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { state.dragBy(it) },
                    onDragStopped = { state.settle(it) },
                ),
        ) {
            // 内容按全屏测量（row 0 = 顶栏槽 = 封面顶沿），从卡片顶沿向下铺开、
            // 越出卡片的部分被卡片裁掉——封面天然骑在卡片上部（AM 同款）。
            // 内容透明度：行程前段交给下方迷你条内容镜像（播放栏承接），中段起
            // 才渐入接管（late-fade，避免播放页大封面在早期叠在迷你条上穿帮）；
            // 黑色底座同步变实 —— 但**延后起坡**（前 45% 行程保持材质本色，
            // 后 55% 才过渡到播放页黑底），展开过程底色从玻璃本色平滑渐暗，
            // 落位仍是纯黑（播放页模糊背景图加载失败时兜底）。
            Box(
                Modifier
                    .drawBehind {
                        val p = state.effectiveProgress.coerceIn(0f, 1f)
                        drawRect(Color.Black.copy(alpha = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)))
                    }
                    .graphicsLayer {
                        val p = state.effectiveProgress.coerceIn(0f, 1f)
                        alpha = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
                    }
                    .layout { measurable, constraints ->
                    val fullH = if (state.screenPx > 0f) {
                        state.screenPx.roundToInt()
                    } else {
                        constraints.maxHeight
                    }
                    // 内容按全屏宽测量（最终布局不随卡片变形）；卡片窄于全屏时
                    // 水平居中放置，左右越出卡片的部分被卡片层裁掉
                    val fullW = if (state.screenW > 0f) {
                        state.screenW.roundToInt().coerceAtLeast(constraints.maxWidth)
                    } else {
                        constraints.maxWidth
                    }
                    val placeable = measurable.measure(
                        Constraints(
                            minWidth = fullW,
                            maxWidth = fullW,
                            minHeight = fullH,
                            maxHeight = fullH,
                        ),
                    )
                    layout(constraints.maxWidth, fullH) {
                        placeable.placeRelative(-(fullW - constraints.maxWidth) / 2, 0)
                    }
                },
            ) {
                // 播放页内容注册到 sheet 自己的取景层：顶栏按钮 / band / 液态皮肤
                // 采样它=采样播放页本身（黑底 + 封面），而不是外层主屏的白色曲库页。
                // 取景层挂在这块（顶栏槽的兄弟节点）→ 顶栏采样是兄弟取样，不成环。
                Box(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(sheetGlassBackdrop)
                        .then(
                            if (sheetAnyLiquid) Modifier.liquidLayerBackdrop(sheetLiquidBackdrop) else Modifier,
                        ),
                ) {
                    CompositionLocalProvider(
                        LocalTopBarClearance provides with(density) { headerPx.toDp() },
                        LocalSystemNavBarBottom provides systemNavBarsHeight,
                    ) {
                        SongPlayerScreen(
                            scrollBehavior = sheetScrollBehavior,
                            onBack = { state.collapse() },
                        )
                    }
                }
                // 顶栏槽：与页面模式同一组件，钉在面板顶沿。覆盖两条取景层为 sheet
                // 自己的——此前沿用外层主屏取景层，采到白色曲库页 → 按钮底板显亮。
                CompositionLocalProvider(
                    LocalGlassTopAppBarBackdrop provides sheetGlassBackdrop,
                    LocalLiquidBackdrop provides if (sheetAnyLiquid) sheetLiquidBackdrop else null,
                ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .onSizeChanged { headerPx = it.height },
                ) {
                    if (songId != null) {
                        // 外部曲源（Majdata 自制谱试听：songId 为负数合成 id）：与路由
                        // 播放页同口径，标题/副标题走 Track 自带值，隐藏收藏 star
                        val tr = playingState.track
                        val external = songId < 0
                        SongDetailTopBarSlot(
                            songId = songId,
                            scrollBehavior = sheetScrollBehavior,
                            onBack = { state.collapse() },
                            // sheet 只会从迷你播放条展开：返回动作恒为「收起回播放条」→ 下箭头
                            backAsDownArrow = true,
                            titleOverride = when {
                                queuePanelVisible -> "播放列表"
                                external -> tr?.title
                                else -> null
                            },
                            subtitleOverride = when {
                                queuePanelVisible -> "当前播放: ${tr?.title ?: ""}"
                                external -> tr?.artist
                                else -> null
                            },
                            externalCovers = if (external) tr?.coverCandidates.orEmpty() else emptyList(),
                            showFavorite = !external,
                            programCollapsed = queuePanelVisible,
                        )
                    }
                }
                } // CompositionLocalProvider（顶栏取景层覆盖为 sheet 自身）
            }

            // ── 迷你条内容镜像：播放栏承接动画 ──
            // 卡片从迷你条矩形原位生长，起点内容直接呈现迷你条自身布局（封面/文字/
            // 按钮与真实迷你条逐像素同构，起跳瞬间完全重合、零跳变）；随卡片拉开
            // 内容随之拉伸（文字列 weight 撑满、按钮滑向右端），同时按进度渐出，
            // 交叉过渡给下方 late-fade 的全屏播放页内容（AM「播放栏变成播放页」）。
            // alpha 全在 draw 相位逐帧更新零重组；落位后整层卸载（derivedStateOf
            // 只跨阈值重组一次），不残留可点击的镜像。
            val miniMirrorVisible by remember {
                derivedStateOf { state.effectiveProgress < 0.999f }
            }
            if (miniMirrorVisible) {
                NowPlayingBarContent(
                    state = PlayerBarSnapshot.of(playingState),
                    liquid = miniLiquid,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(with(density) { state.barHeightPx.toDp().coerceAtLeast(48.dp) })
                        .graphicsLayer {
                            alpha = (1f - state.effectiveProgress.coerceIn(0f, 1f))
                        },
                )
            }
        }
    }
}
