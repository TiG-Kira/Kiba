package com.kira.kiba.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Kiba 4.0 设计底座（单一事实来源）。
 *
 * ## 为什么要有一层 token
 * 4.0 之前全项目是「就地写 8dp / 16dp / 12dp 圆角」，同一层级的东西在不同页面
 * 长着不同的尺寸，改一次版式要翻几十个文件。这里把**间距 / 圆角 / 字阶 / 描边**
 * 收敛成一组带语义的名字，页面只表达意图（「这是个分组容器」「这是脚注」），
 * 不再关心具体像素。
 *
 * ## 三条硬约束（改版时不许破）
 * 1. **颜色只走 miuix colorScheme**——玻璃取景层按 surface 采样，混入硬编码底色
 *    会让顶栏 / 底栏的折射发脏（见 [com.kira.kiba.ui.theme.KibaTheme] 的底座注释）。
 * 2. **舞萌原生素材不抽象化**——封面流派描边、SD/DX 贴图、难度等级徽章、
 *    评级 / 连击 / 同步贴图、名牌框，这些是游戏本体的视觉语言，一律照原样使用。
 *    本文件只负责**它们周围**的版式。
 * 3. **动效走 [KibaMotion]**——低端机关动画的闸门在那一层，别在这里写死时长。
 */
object KibaDimens {

    // ── 间距（4dp 栅格）──
    /** 2dp：徽章与文字之间的贴合缝。 */
    val hair: Dp = 2.dp
    /** 4dp：紧邻元素（徽章内边距、图标与字之间）。 */
    val xs: Dp = 4.dp
    /** 8dp：列表项之间、卡片内相邻行。 */
    val s: Dp = 8.dp
    /** 12dp：卡片内的块间距。 */
    val m: Dp = 12.dp
    /** 16dp：页面左右边距（与顶栏大标题的 titlePadding 对齐，改了会错位）。 */
    val gutter: Dp = 16.dp
    /** 20dp：卡片内边距（信息密度高于 16dp 的紧凑行）。 */
    val panel: Dp = 16.dp
    /** 24dp：分组之间。 */
    val section: Dp = 24.dp
    /** 32dp：主视觉与正文之间的呼吸。 */
    val breath: Dp = 32.dp

    // ── 圆角 ──
    /** 8dp：徽章 / 小胶囊。 */
    val radiusChip: Dp = 8.dp
    /** 12dp：封面、输入框这类「小方块」。 */
    val radiusTile: Dp = 12.dp
    /** 18dp：标准卡片（分组容器、列表行容器）。 */
    val radiusCard: Dp = 18.dp
    /** 24dp：主视觉卡（Rating Hero）。 */
    val radiusHero: Dp = 24.dp

    // ── 行高（点击热区）──
    /** 列表行最小高度：低于 48dp 不合格。 */
    val rowMin: Dp = 48.dp
    /** 封面尺寸档位：列表行 56 / 详情页 88 / 主视觉 72。 */
    val coverRow: Dp = 56.dp
    val coverDetail: Dp = 88.dp
}

/** 形状 token——统一从 [KibaDimens] 取圆角，避免各处自己 new 一个 RoundedCornerShape。 */
object KibaShapes {
    val chip = RoundedCornerShape(KibaDimens.radiusChip)
    val tile = RoundedCornerShape(KibaDimens.radiusTile)
    val card = RoundedCornerShape(KibaDimens.radiusCard)
    val hero = RoundedCornerShape(KibaDimens.radiusHero)
}

/**
 * 字阶（4.0 收敛后的五档）。
 *
 * 规则：**一屏之内不超过四档**。标题与正文的字号差要≥3sp，层级靠对比而不是靠加粗。
 * - [eyebrow] 分组眉标：11sp / Medium / 0.4sp 字距（中文不撑字距，仅用于数字与拉丁字母混排）
 * - [rowTitle] 列表主标题：16sp / Medium
 * - [rowMeta] 列表副标题：12.5sp / Normal / 次要色
 * - [display] 主视觉数字：40sp / Bold / tabular（Rating 这类要竖排对齐的数字）
 * - [caption] 说明文字：11sp / Normal
 */
object KibaType {

    /** 分组眉标（SectionTitle 用）。 */
    val eyebrow: TextStyle
        @Composable get() = MiuixTheme.textStyles.footnote2.copy(
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.4.sp,
        )

    /** 列表行主标题。 */
    val rowTitle: TextStyle
        @Composable get() = MiuixTheme.textStyles.headline1.copy(
            fontSize = 16.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Medium,
        )

    /** 列表行副标题（曲师 / 流派 / 状态）。 */
    val rowMeta: TextStyle
        @Composable get() = MiuixTheme.textStyles.body2.copy(
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Normal,
        )

    /** 说明性脚注（弹层、卡片摘要）。 */
    val caption: TextStyle
        @Composable get() = MiuixTheme.textStyles.footnote1.copy(
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )

    /** 主视觉大数字：所有数字等宽（tnum），竖排不会跳位。 */
    val display: TextStyle
        @Composable get() = MiuixTheme.textStyles.title1.copy(
            fontSize = 40.sp,
            lineHeight = 44.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        )

    /** 主视觉里的中等数字（Best35 / Best15 这类分项）。 */
    val statValue: TextStyle
        @Composable get() = MiuixTheme.textStyles.title3.copy(
            fontSize = 20.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
}

/** 发丝线：分组的行间分隔。用主题的 dividerLine，暗色下不会发白。 */
@Composable
fun kibaHairlineColor(): Color = MiuixTheme.colorScheme.dividerLine

/**
 * 语义色 wash（底色）：把强调色压到 8%~14% 铺在容器里。
 * 亮色主题下压得更低（深色底叠色更显脏），暗色下略抬高保证可见。
 */
@Composable
fun kibaWash(color: Color, strong: Boolean = false): Color {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val alpha = when {
        strong && dark -> 0.22f
        strong -> 0.14f
        dark -> 0.14f
        else -> 0.08f
    }
    return color.copy(alpha = alpha)
}
