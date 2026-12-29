// Copyright 2026, Kira contributors
// SPDX-License-Identifier: LicenseRef-MITNC-1.1

package com.kira.kiba.ui.songs

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.kira.kiba.R
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 曲库页国服动态背景（4.3.5）。
 *
 * 完全复刻上游 MaimaiData `MaimaiDxBackgroundView` 的 6 层逐帧绘制：
 *  1. 铺满全屏的径向渐变底（粉→品红→紫→青）；
 *  2. 500s 匀速旋转的几何图案（bg_pattern, alpha 0.42）；
 *  3. 7 个上升 / 下落的方块与星星（riseAndFade）；
 *  4. 中心同心圆：静态黄光晕 + 100s 缓动逆转彩环 + 110s 逆转白环；
 *  5. 8 个 3D 环绕物：整组 70s 顺时针 + 各自独立自转；
 *  6. 四角固定机台装饰。
 *
 * 性能约定：时钟是 [State]，只在 draw 阶段读 `.value`，逐帧只失效绘制、不触发重组；
 * 素材解码一次后常驻；[running]=false 时停钟不空转。
 */

/** 逐帧累加的真实秒数（draw 阶段读取，只失效绘制不重组）。 */
@Composable
fun rememberMaimaiBgTime(running: Boolean): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var previous = 0L
        while (true) {
            withFrameNanos { now ->
                if (previous != 0L) time.floatValue += (now - previous) / 1_000_000_000f
                previous = now
            }
        }
    }
    return time
}

/** 解码一张 drawable-nodpi 素材为 ImageBitmap（失败返回 1×1 透明，避免 NPE）。 */
@Composable
private fun rememberBgBitmap(resId: Int): ImageBitmap {
    val context = LocalContext.current
    return remember(resId) {
        val bmp = BitmapFactory.decodeResource(context.resources, resId)
        bmp?.asImageBitmap() ?: ImageBitmap(1, 1)
    }
}

/** 曲库动态背景，铺在列表最底层；[running] 页面不可见时置 false 停钟。 */
@Composable
fun MaimaiDynamicBackground(
    modifier: Modifier = Modifier,
    running: Boolean = true,
) {
    val time = rememberMaimaiBgTime(running)
    val pattern = rememberBgBitmap(R.drawable.bg_pattern)
    val circleColorful = rememberBgBitmap(R.drawable.bg_circle_colorful)
    val circleWhite = rememberBgBitmap(R.drawable.bg_circle_white)
    val circleYellow = rememberBgBitmap(R.drawable.bg_circle_yellow)
    val tileGreen = rememberBgBitmap(R.drawable.bg_tile_green)
    val tilePurpleLeft = rememberBgBitmap(R.drawable.bg_tile_purple_left)
    val tilePurpleRight = rememberBgBitmap(R.drawable.bg_tile_purple_right)
    val starPink = rememberBgBitmap(R.drawable.bg_star_pink)
    val starYellow = rememberBgBitmap(R.drawable.bg_star_yellow)
    val cube = rememberBgBitmap(R.drawable.bg_3d_cube)
    val starSmall = rememberBgBitmap(R.drawable.bg_3d_star_small)
    val stars = rememberBgBitmap(R.drawable.bg_3d_stars)
    val gloveBlue = rememberBgBitmap(R.drawable.bg_3d_glove_blue)
    val glovePink = rememberBgBitmap(R.drawable.bg_3d_glove_pink)
    val circlePink = rememberBgBitmap(R.drawable.bg_3d_pink)
    val circleOrange = rememberBgBitmap(R.drawable.bg_3d_orange)
    val topLeft = rememberBgBitmap(R.drawable.bg_top_left)
    val topRight = rememberBgBitmap(R.drawable.bg_top_right)
    val bottomLeft = rememberBgBitmap(R.drawable.bg_bottom_left)
    val bottomRight = rememberBgBitmap(R.drawable.bg_bottom_right)

    Canvas(modifier) {
        val t = time.value
        drawMaimaiField(
            t = t,
            pattern = pattern, circleColorful = circleColorful, circleWhite = circleWhite,
            circleYellow = circleYellow, tileGreen = tileGreen, tilePurpleLeft = tilePurpleLeft,
            tilePurpleRight = tilePurpleRight, starPink = starPink, starYellow = starYellow,
            cube = cube, starSmall = starSmall, stars = stars, gloveBlue = gloveBlue,
            glovePink = glovePink, circlePink = circlePink, circleOrange = circleOrange,
            topLeft = topLeft, topRight = topRight, bottomLeft = bottomLeft, bottomRight = bottomRight,
        )
    }
}

/** 6 层绘制主入口。尺寸全部按宽度 w 为基准，与上游一致。 */
private fun DrawScope.drawMaimaiField(
    t: Float,
    pattern: ImageBitmap, circleColorful: ImageBitmap, circleWhite: ImageBitmap,
    circleYellow: ImageBitmap, tileGreen: ImageBitmap, tilePurpleLeft: ImageBitmap,
    tilePurpleRight: ImageBitmap, starPink: ImageBitmap, starYellow: ImageBitmap,
    cube: ImageBitmap, starSmall: ImageBitmap, stars: ImageBitmap, gloveBlue: ImageBitmap,
    glovePink: ImageBitmap, circlePink: ImageBitmap, circleOrange: ImageBitmap,
    topLeft: ImageBitmap, topRight: ImageBitmap, bottomLeft: ImageBitmap, bottomRight: ImageBitmap,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val cx = w / 2f
    val cy = h / 2f

    // 1. 径向渐变底
    val radius = hypot(w / 2.0, h / 2.0).toFloat() * 1.05f
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFFFFBCD7), 0.27f to Color(0xFFFFBCD7),
                0.35f to Color(0xFFFC9CCC), 0.56f to Color(0xFFFF97EF),
                0.77f to Color(0xFFBF9CFF), 0.98f to Color(0xFF55E5FD),
            ),
            center = Offset(cx, cy), radius = radius, tileMode = TileMode.Clamp,
        ),
        size = androidx.compose.ui.geometry.Size(w, h),
    )

    // 2. 旋转几何图案（500s 匀速），绕中心
    drawRotatedScaled(pattern, cx, cy, ((t / 500.0 * 360.0) % 360.0).toFloat(), scale = max(w, h) * 1.15f / pattern.width, alpha = 0.42f)

    // 3. 漂浮方块与星星
    drawFloat(tileGreen, 0.20f, 0.75f, 0.75f, cy - 0.20f * w, 12f, 0f, false, t, w)
    drawFloat(tilePurpleLeft, 0.175f, 0.625f, 0.0375f, cy - 0.30f * w, 15f, 3f, false, t, w)
    drawFloat(tilePurpleRight, 0.125f, 0.375f, 0.675f, cy - 0.375f * w, 10f, 1.5f, false, t, w)
    drawFloat(starPink, 0.08f, 0.26f, 0.12f, cy - 0.10f * w, 6f, 4f, true, t, w)
    drawFloat(starPink, 0.125f, 0.375f, 0.55f, cy - 0.34f * w, 8f, 4f, true, t, w)
    drawFloat(starYellow, 0.0925f, 0.275f, 0.295f, cy + 0.375f * w, 7f, 0.5f, false, t, w)

    // 4. 中心同心圆
    drawBitmapAt(circleYellow, cx - 0.5f * w, cy - 0.25f * w, 1.0f * w, 0.5f * w) // 黄光晕静态
    val eased = cubicBezier010199(((t % 100.0) / 100.0).toFloat())
    drawRotatedScaled(circleColorful, cx, cy, -(eased * 360f), scale = (1.165f * w) / max(1, circleColorful.width)) // 彩环 100s 缓动逆转
    drawRotatedScaled(circleWhite, cx, cy, -(((t / 110.0 * 360.0) % 360.0).toFloat()), scale = (0.885f * w) / max(1, circleWhite.width)) // 白环 110s 逆转

    // 5. 3D 环绕物：整组 70s 顺时针（translate→rotate→translate 回）
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(((t / 70.0 * 360.0) % 360.0).toFloat())
    canvas.translate(-cx, -cy)
    drawOrbit(cube, 0.0875f, 0.0875f, 0.075f, 0.25f, w, cx, cy, 18f, 1f, t)
    drawOrbit(cube, 0.1125f, 0.10f, 0.7875f, 0.625f, w, cx, cy, 25f, -1f, t)
    drawOrbit(starSmall, 0.0375f, 0.045f, 0.5125f, 0.35f, w, cx, cy, 15f, 1f, t)
    drawOrbit(stars, 0.10f, 0.0875f, 0.675f, 1.20f, w, cx, cy, 28f, 1f, t)
    drawOrbit(gloveBlue, 0.075f, 0.08f, 0.625f, 0.15f, w, cx, cy, 20f, -1f, t)
    drawOrbit(glovePink, 0.14f, 0.165f, 0.50f, 0.10f, w, cx, cy, 16f, -1f, t)
    drawOrbit(circlePink, 0.125f, 0.125f, 0.20f, 0.75f, w, cx, cy, 30f, -1f, t)
    drawOrbit(circleOrange, 0.125f, 0.125f, 0.675f, 1.00f, w, cx, cy, 30f, 1f, t)
    canvas.restore()

    // 6. 四角装饰
    drawCorner(topRight, w - 0.50f * w, 0f, 0.50f * w)
    drawCorner(topLeft, 0f, 0f, 1.00f * w)
    drawCorner(bottomLeft, 0f, h - (0.6125f * w) * bottomLeft.height / bottomLeft.width, 0.6125f * w)
    drawCorner(bottomRight, 0f, h - (1.00f * w) * bottomRight.height / bottomRight.width, 1.00f * w)
}

/** riseAndFade 漂浮元素（itemW/itemH/baseX 以 w 的比例给出）。 */
private fun DrawScope.drawFloat(
    bmp: ImageBitmap, itemWf: Float, itemHf: Float, baseXf: Float, baseY: Float,
    duration: Float, delay: Float, moveDownward: Boolean, t: Float, w: Float,
) {
    val itemW = itemWf * w
    val itemH = itemHf * w
    val baseX = baseXf * w
    val progress = (((t + delay) % duration) / duration)
    val currentY = if (moveDownward) baseY + (-1.5f + 3.0f * progress) * itemH
    else baseY + (1.5f - 3.0f * progress) * itemH
    val alpha = when {
        progress < 0.10f -> progress / 0.10f
        progress > 0.90f -> (1.0f - progress) / 0.10f
        else -> 1.0f
    }.coerceIn(0f, 1f)
    val itemCx = baseX + itemW / 2f
    val itemCy = currentY + itemH / 2f
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(itemCx, itemCy)
    if (moveDownward) canvas.scale(1f, -1f)
    drawBitmapAt(bmp, -itemW / 2f, -itemH / 2f, itemW, itemH, alpha)
    canvas.restore()
}

/** 绕给定中心旋转并等比缩放绘制。 */
private fun DrawScope.drawRotatedScaled(bmp: ImageBitmap, cx: Float, cy: Float, angle: Float, scale: Float, alpha: Float = 1f) {
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(angle)
    canvas.scale(scale, scale)
    drawImage(
        image = bmp,
        dstOffset = IntOffset((-bmp.width / 2f).roundToInt(), (-bmp.height / 2f).roundToInt()),
        dstSize = IntSize(bmp.width.coerceAtLeast(1), bmp.height.coerceAtLeast(1)),
        alpha = alpha,
    )
    canvas.restore()
}

/** 把位图绘制到指定矩形（dst 用 IntOffset/IntSize）。 */
private fun DrawScope.drawBitmapAt(bmp: ImageBitmap, left: Float, top: Float, w: Float, h: Float, alpha: Float = 1f) {
    drawImage(
        image = bmp,
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        alpha = alpha,
    )
}

/** 3D 环绕单体：相对组中心定位 + 自身自转。 */
private fun DrawScope.drawOrbit(
    bmp: ImageBitmap, itemWf: Float, itemHf: Float, leftF: Float, topF: Float,
    w: Float, cx: Float, cy: Float, selfDuration: Float, direction: Float, t: Float,
) {
    val itemW = itemWf * w
    val itemH = itemHf * w
    val dx = (leftF * w + itemW / 2f) - cx
    val dy = (topF * w + itemH / 2f) - 0.5f * w
    val selfAngle = ((t / selfDuration * 360.0 * direction) % 360.0).toFloat()
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(cx + dx, cy + dy)
    canvas.rotate(selfAngle)
    drawBitmapAt(bmp, -itemW / 2f, -itemH / 2f, itemW, itemH)
    canvas.restore()
}

/** 按给定左上角宽度绘制角装饰，高度按素材比例。 */
private fun DrawScope.drawCorner(bmp: ImageBitmap, left: Float, top: Float, cornerW: Float) {
    val cornerH = cornerW * (bmp.height.toFloat() / bmp.width.toFloat())
    drawBitmapAt(bmp, left, top, cornerW, cornerH)
}

/** cubic-bezier(.01,.99,.28,.99)：Newton 迭代求 x→t 再算 y，近似上游 PathInterpolator。 */
private fun cubicBezier010199(x: Float): Float {
    val x1 = 0.01f; val y1 = 0.99f; val x2 = 0.28f; val y2 = 0.99f
    var t = x
    repeat(6) {
        val omt = 1f - t
        val bez = 3f * omt * omt * t * x1 + 3f * omt * t * t * x2 + t * t * t
        val d = 3f * omt * omt * x1 + 6f * omt * t * (x2 - x1) + 3f * t * t * (1f - x2)
        if (kotlin.math.abs(d) < 1e-6f) return@repeat
        t = (t - (bez - x) / d).coerceIn(0f, 1f)
    }
    val omt = 1f - t
    return 3f * omt * omt * t * y1 + 3f * omt * t * t * y2 + t * t * t
}
