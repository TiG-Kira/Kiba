package com.kira.kiba.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * 底栏滚动收窄几何与动画口径 —— 移植自 AM++（Zennmn/AM-plus-plus）的
 * `GlassBarCollapsePolicy` / `GlassBarCollapseSprings`，GPLv3 项目的实现参考，
 * 数值口径逐条对照，保证「完全复刻」：
 *
 * 进度 0 = 一条装着全部 tab 的胶囊；1 = 收窄的胶囊（只剩当前页 tag）+ 中间的迷你
 * 播放条 + 右端脱离的搜索控件，三者共享一条底边线。全部几何都是两端测量值的
 * 线性插值，progress=0 精确还原展开态；弹簧过冲（Q 弹）直接进几何。
 *
 * 所有函数入参出参均为像素；弹簧输出允许越过 [0,1]（收窄方向 >1、展开方向 <0），
 * 只有 alpha 与命中开关钳制在 [0,1]，几何故意不钳 —— 过冲可见才像 AM。
 */
object BarCollapsePolicy {
    /**
     * 收窄态控件高度（左胶囊 / 迷你条 / 右搜索控件三者同高，一排圆）。
     * AM++ 口径 CONTROL = MINI 高（43dp，比 NAV 56dp 矮 → 收窄态高度下降、底边
     * 对齐下沉）。本项目迷你条封面最小 44dp，43dp 装不下，取 Apple 官方
     * miniplayer 规格 48dp（与 NowPlayingBar 的 heightIn(min=48) 同源）——
     * 同样满足「收窄后比展开底栏矮一截、三个控件互相平行」。
     */
    const val CONTROL_DP = 48f

    /** 收窄的胶囊、迷你播放条、脱离的搜索控件之间的间距。 */
    const val GAP_DP = 8

    /** 弹簧输出的带符号钳制（行程占比）：只切极端，弹簧形状两侧不变。 */
    const val SPRING_OVERSHOOT_LIMIT = 0.09f

    /** 非有限输入一律回落 0。 */
    fun progress(value: Float): Float = if (!value.isFinite()) 0f else value.coerceIn(0f, 1f)

    /** 不钳制的插值（几何要过冲）；非有限输入保留 from。 */
    fun lerp(from: Float, to: Float, p: Float): Float =
        if (!from.isFinite() || !to.isFinite() || !p.isFinite()) {
            if (from.isFinite()) from else 0f
        } else {
            from + (to - from) * p
        }

    /** 弹簧输出钳到 [-limit, 1+limit]，保留弹簧自己的形状。 */
    fun sprungFraction(value: Float, limit: Float = SPRING_OVERSHOOT_LIMIT): Float =
        if (!value.isFinite()) 0f else value.coerceIn(-limit, 1f + limit)

    /**
     * 过冲方向各自的振幅只作用于「过出 [0,1] 的部分」：可见行程在任何振幅下都一致，
     * 0% 设置就剩下纯收窄。
     */
    fun sprungFraction(
        value: Float,
        collapseScale: Float,
        expandScale: Float,
        limit: Float = SPRING_OVERSHOOT_LIMIT,
    ): Float {
        val clamped = sprungFraction(value, limit)
        val base = progress(clamped)
        val excess = clamped - base
        if (excess == 0f) return base
        val raw = if (excess > 0f) collapseScale else expandScale
        val scale = if (raw.isFinite() && raw >= 0f) raw else 1f
        return base + excess * scale
    }

    /**
     * 过冲给控件宽度附加的位移（相对 [travelPx]）。符号保留：收窄（p>1）控件比
     * 收窄宽度更窄（Q 弹），展开（p<0）比展开宽度更宽、朝间隙里长。
     * [maxExpandReboundPx] 是生长边能长的空间（与迷你条的 gap），超出部分钳掉。
     */
    fun reboundOffset(
        travelPx: Float,
        p: Float,
        collapseScale: Float = 1f,
        expandScale: Float = 1f,
        maxExpandReboundPx: Float = Float.POSITIVE_INFINITY,
    ): Float {
        if (!travelPx.isFinite() || !p.isFinite()) return 0f
        val fraction = sprungFraction(p, collapseScale, expandScale)
        val excess = fraction - progress(fraction)
        if (excess == 0f) return 0f
        val offset = travelPx * excess
        if (offset <= 0f || !maxExpandReboundPx.isFinite()) return offset
        return offset.coerceAtMost(maxExpandReboundPx.coerceAtLeast(0f))
    }

    /**
     * 胶囊的行进宽度。起点边锚定在行上，只有终点边移动——整个运动都发生在朝向
     * 迷你条的那一侧；宽度是弹簧的不钳插值。
     */
    fun capsuleWidth(
        expandedWidth: Float,
        collapsedWidth: Float,
        p: Float,
        collapseReboundScale: Float = 1f,
        expandReboundScale: Float = 1f,
        maxExpandReboundPx: Float = Float.POSITIVE_INFINITY,
    ): Float {
        val resting = lerp(expandedWidth, collapsedWidth, progress(p)).coerceAtLeast(0f)
        if (!expandedWidth.isFinite() || !collapsedWidth.isFinite()) return resting
        val rebound = reboundOffset(
            travelPx = collapsedWidth - expandedWidth,
            p = p,
            collapseScale = collapseReboundScale,
            expandScale = expandReboundScale,
            maxExpandReboundPx = maxExpandReboundPx,
        )
        return (resting + rebound).coerceAtLeast(0f)
    }

    /** 行进中的控件高度，钳到 0。 */
    fun capsuleHeight(expandedHeight: Float, collapsedHeight: Float, p: Float): Float =
        lerp(expandedHeight, collapsedHeight, sprungFraction(p)).coerceAtLeast(0f)

    /**
     * 收窄控件下沉多少，让它的**底边落在展开底栏的底边**上。调用方传**收窄态**的
     * 控件高度（传实时高度会把自己抵消成 0）。
     */
    fun collapseDrop(expandedBoxHeightPx: Float, collapsedControlHeightPx: Float, p: Float): Float {
        if (!expandedBoxHeightPx.isFinite() || !collapsedControlHeightPx.isFinite()) return 0f
        val span = ((expandedBoxHeightPx - collapsedControlHeightPx) / 2f).coerceAtLeast(0f)
        return span * progress(p)
    }

    /** 迷你条边距：相对行自身展开边距向内量。 */
    fun miniStartMargin(expandedMargin: Float, capsuleWidth: Float, gap: Float, p: Float): Float =
        lerp(expandedMargin, expandedMargin + capsuleWidth + gap, p)

    /** 同 [miniStartMargin]；[endReserve] 是脱离控件的宽度加间距。 */
    fun miniEndMargin(expandedMargin: Float, endReserve: Float, p: Float): Float =
        lerp(expandedMargin, expandedMargin + endReserve, p)

    /**
     * 迷你条越过自己中心再下沉的量，只在收窄弹簧自己的过冲上开启，并被
     * [springOvershoot] 归一化 —— 下沉继承弹簧的时序，整个行程与静止态精确为 0。
     */
    fun miniSinkOvershoot(amplitudePx: Float, springOvershoot: Float, p: Float): Float {
        if (!amplitudePx.isFinite() || amplitudePx <= 0f) return 0f
        if (!springOvershoot.isFinite() || springOvershoot <= 0f) return 0f
        if (!p.isFinite()) return 0f
        // 钳在弹簧自己的峰值上：被打断的动画可能报告更大的超出量，放过去会把
        // 迷你条压进行下面。
        val excess = (p - progress(p)).coerceIn(0f, springOvershoot)
        return amplitudePx * (excess / springOvershoot)
    }

    /**
     * 内容交叉淡化。两个窗口重叠，底栏永远不会画出空帧；面板材质不属于任何一层：
     * 只有 glyph 行与选中液滴淡出。
     */
    fun expandedContentAlpha(p: Float): Float = 1f - smoothStep(progress(p), 0.43f, 0.72f)

    /** 见 [expandedContentAlpha]。 */
    fun compactContentAlpha(p: Float): Float = smoothStep(progress(p), 0.52f, 0.82f)

    /** 脱离的搜索控件更晚淡入，底栏不会同时出现两个搜索入口。 */
    fun searchAlpha(p: Float): Float = smoothStep(progress(p), 0.60f, 0.85f)

    /**
     * 脱离搜索控件的行进宽度：从展开时的 tab 格宽收窄，但带着**胶囊的**回弹——
     * 继承的过冲以整行的行程对着同一个收窄宽度计量，在 [0,1] 内为 0，可见行程就是
     * 它自己的几何，只有过冲不同。
     */
    fun searchWidth(
        expandedCellWidth: Float,
        collapsedWidth: Float,
        expandedRowWidth: Float,
        p: Float,
        collapseReboundScale: Float = 1f,
        expandReboundScale: Float = 1f,
        maxExpandReboundPx: Float = Float.POSITIVE_INFINITY,
    ): Float {
        val resting = lerp(expandedCellWidth, collapsedWidth, progress(p)).coerceAtLeast(0f)
        if (!expandedCellWidth.isFinite() || !collapsedWidth.isFinite()) return resting
        // 回弹以整行的行程计量，不是控件自己的：这个控件只走一格，胶囊走的是整行。
        val rebound = reboundOffset(
            travelPx = collapsedWidth - expandedRowWidth,
            p = p,
            collapseScale = collapseReboundScale,
            expandScale = expandReboundScale,
            maxExpandReboundPx = maxExpandReboundPx,
        )
        return (resting + rebound).coerceAtLeast(0f)
    }

    /** 只有可见的搜索入口接输入；在那之前 tab 条就是进搜索的路。 */
    fun searchInteractive(p: Float): Boolean = searchAlpha(p) > 0.5f

    /** 胶囊恰好在 tab 行放弃它的那一刻接管整行，交接没有缝隙。 */
    fun compactInteractive(p: Float): Boolean = !expandedInteractive(p)

    /** tab 行基本淡出后停止接点击。 */
    fun expandedInteractive(p: Float): Boolean = expandedContentAlpha(p) > 0.5f

    private fun smoothStep(value: Float, start: Float, end: Float): Float {
        if (end <= start) return if (value >= end) 1f else 0f
        val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * 每个方向一条完整的弹簧：收窄发生时行已经腾空，可以松一点、弹得明显；展开要往
 * 迷你条的方向长回来，收着点。调用方必须在计算 target 的那一帧按方向挑弹簧
 * （`Animatable.animateTo` 只在动画启动时采纳 spec）。
 */
object BarCollapseSprings {
    /** 收窄：bounce 0.30 → 阻尼 0.70，清晰可见的回弹。 */
    const val CollapseBounce = 0.30f

    /** 展开：bounce 0.245 → 阻尼 0.755，给回来的邻居留点分寸。 */
    const val ExpandBounce = 0.245f

    /** 刚度决定过冲窗口的长度：k=250 读起来是回弹，不是抖动。 */
    const val Stiffness = 250f

    fun dampingRatio(bounce: Float): Float = (1f - bounce).coerceIn(0.05f, 1f)

    /**
     * 第一次过冲占行程的比例，`exp(-pi * z / sqrt(1 - z^2))`，从 bounce 推导而不是
     * 查表，重调 [CollapseBounce] 时它会跟着动。
     */
    val CollapseOvershoot: Float = run {
        val z = dampingRatio(CollapseBounce).toDouble()
        exp(-PI * z / sqrt(1.0 - z * z)).toFloat()
    }

    /** 展开方向第一次过冲，推导同 [CollapseOvershoot]。 */
    val ExpandOvershoot: Float = run {
        val z = dampingRatio(ExpandBounce).toDouble()
        exp(-PI * z / sqrt(1.0 - z * z)).toFloat()
    }

    /** 收窄方向（展开 → 收窄）。 */
    val CollapseSpec: SpringSpec<Float> = spring(
        dampingRatio = dampingRatio(CollapseBounce),
        stiffness = Stiffness,
        visibilityThreshold = 0.001f,
    )

    /** 展开方向（收窄 → 展开）。 */
    val ExpandSpec: SpringSpec<Float> = spring(
        dampingRatio = dampingRatio(ExpandBounce),
        stiffness = Stiffness,
        visibilityThreshold = 0.001f,
    )
}

/**
 * 收窄动画的唯一属主：导航胶囊几何、迷你条横纵位移三条 Animatable 一套状态机。
 *
 * 滚动累计 ≥ 阈值收窄、反向 ≥ 阈值展开（由外部 NestedScrollConnection 喂 intent）；
 * 点击左胶囊 = 展开；点击搜索控件 = 展开 + 跳页。三条通道共享一次动画请求，
 * 迷你条横纵两轴按 AM++ 原口径错峰 50ms、带各自的弹簧与初速度继承。
 */
class BarCollapseState(private val scope: CoroutineScope) {
    private val barAnim = Animatable(0f)
    private val miniHorizontalAnim = Animatable(0f)
    private val miniVerticalAnim = Animatable(0f)
    private var motionJob: Job? = null
    private var targetCollapsed = false

    var isRunning by mutableStateOf(false)
        private set

    /** 胶囊 / 搜索控件的几何进度（含弹簧过冲，几何消费方自己决定钳不钳）。 */
    val progress: Float get() = barAnim.value

    /** 迷你条横向让位进度（弹簧原值，边距消费方过 sprungFraction）。 */
    val miniHorizontal: Float get() = miniHorizontalAnim.value

    /** 迷你条纵向下沉进度。 */
    val miniVertical: Float get() = miniVerticalAnim.value

    val isCollapsed: Boolean get() = targetCollapsed

    /** 请求收窄 / 展开。重复同向请求忽略；反向请求带三条通道的当前速度续跑。 */
    fun request(collapsed: Boolean) {
        if (targetCollapsed == collapsed) return
        val target = if (collapsed) 1f else 0f
        // 短促反向（动画进行中、迷你条剩余行程很短）：换用无过冲的 settle 弹簧，
        // 避免方向反复横跳时越弹越大。
        val shortReversal = isRunning && abs(target - BarCollapsePolicy.progress(miniVerticalAnim.value)) <= 0.35f
        val barVelocity = barAnim.velocity
        val horizontalVelocity = miniHorizontalAnim.velocity
        val verticalVelocity = miniVerticalAnim.velocity
        motionJob?.cancel()
        targetCollapsed = collapsed
        isRunning = true
        val spec = if (collapsed) BarCollapseSprings.CollapseSpec else BarCollapseSprings.ExpandSpec
        val horizontalSpec = if (shortReversal) MiniSettleSpec else MiniHorizontalSpec
        val verticalSpec = when {
            shortReversal -> MiniSettleSpec
            collapsed -> MiniSinkSpec
            else -> MiniLiftSpec
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                coroutineScope {
                    // 错峰：展开先动横向、收窄先动纵向 —— 与 AM++ 完全同口径。
                    launch {
                        if (!collapsed && !shortReversal) delay(MiniStaggerMs)
                        miniHorizontalAnim.animateTo(target, horizontalSpec, initialVelocity = horizontalVelocity) {}
                    }
                    launch {
                        if (collapsed && !shortReversal) delay(MiniStaggerMs)
                        miniVerticalAnim.animateTo(target, verticalSpec, initialVelocity = verticalVelocity) {}
                    }
                    barAnim.animateTo(target, spec, initialVelocity = barVelocity) {}
                }
            } finally {
                isRunning = false
            }
        }
        motionJob = job
        job.start()
    }

    /** 展开到底栏原样。 */
    fun expand() = request(false)

    private companion object {
        const val MiniStaggerMs = 50L
        private const val MiniSinkDamping = 0.76f

        /** 迷你条横向让位：无过冲感的中速弹簧。 */
        val MiniHorizontalSpec = spring(0.72f, 304.6f, 0.001f)

        /** 纵向下沉（收窄）：更软，让出下沉的迟滞感。 */
        val MiniSinkSpec = spring(MiniSinkDamping, 223.8f, 0.001f)

        /** 纵向抬起（展开）：更硬，跟上胶囊的长回。 */
        val MiniLiftSpec = spring(0.72f, 438.6f, 0.001f)

        /** 短促反向：临界阻尼直达，不来回弹。 */
        val MiniSettleSpec = spring(1f, 438.6f, 0.001f)
    }
}

/** 迷你条下沉过冲的弹簧峰值（阻尼 0.76 的首次过冲占比），UI 层用它归一化下沉深度。 */
val MiniSinkOvershoot: Float = run {
    val z = 0.76.toDouble()
    exp(-PI * z / sqrt(1.0 - z * z)).toFloat()
}

/** 一帧的三控件几何（像素）：底边恒钉在展开底栏的底边（top = 行高 - 当前高）。 */
data class CollapseGeometry(
    val capsuleWidth: Float,
    val controlHeight: Float,
    val top: Float,
    val searchWidth: Float,
)

/**
 * 收窄态三控件（左胶囊 / 迷你条 / 右搜索控件）的行内几何。tab 格宽口径与
 * LiquidNavigationBar 一致（左右各 4dp inset）；搜索控件带**胶囊的**回弹行程
 * （AM++ 口径：它只走一格，回弹以整行的行程计量）。
 */
fun collapseGeometry(
    p: Float,
    rowWidthPx: Float,
    navFullHeightPx: Float,
    controlPx: Float,
    gapPx: Float,
    tabsCount: Int,
): CollapseGeometry {
    val densityPx = if (BarCollapsePolicy.GAP_DP == 0) 1f else gapPx / BarCollapsePolicy.GAP_DP
    val h = BarCollapsePolicy.capsuleHeight(navFullHeightPx, controlPx, p)
    val capW = BarCollapsePolicy.capsuleWidth(rowWidthPx, controlPx, p, 1f, 1f, gapPx)
    val cellWidth = ((rowWidthPx - 8f * densityPx) / tabsCount.coerceAtLeast(1)).coerceAtLeast(0f)
    val searchW = BarCollapsePolicy.searchWidth(cellWidth, controlPx, rowWidthPx, p, 1f, 1f, gapPx)
    return CollapseGeometry(
        capsuleWidth = capW,
        controlHeight = h,
        // AM++ GlassBarCollapseLayout.controls 同款：行内先垂直居中、再随进度
        // 下沉（collapseDrop），p=1 时底边精确对齐展开底栏的底边。
        top = (navFullHeightPx - h) / 2f +
            BarCollapsePolicy.collapseDrop(navFullHeightPx, controlPx, p),
        searchWidth = searchW,
    )
}
