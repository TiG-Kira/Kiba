package com.kira.kiba.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Kiba 宽屏适配（平板 / 折叠展开态 / 横屏）的单一事实来源。
 *
 * 策略：**居中单栏**。手机（< 640dp）完全不受影响；一旦屏幕内容宽度超过
 * 内容最大宽度档位，列表内容就被约束到该宽度并水平居中——长列表行不再被
 * 拉到 800+dp 宽（扫读线过长、卡片失去卡片感）。
 *
 * 已知取舍：顶栏大标题仍由 miuix 骨架按 16dp 边距排版，不会跟随内容居中。
 * 档位定在 640dp（而非 800dp）：640~800dp 区间（大部分折叠屏内屏）错位量
 * 只有几十 dp，可接受；收益是折叠展开态就能获得正确的阅读线宽。
 */
object KibaAdaptive {

    /** 列表 / 设置 / 工具页的内容最大宽度。 */
    val listMaxWidth: Dp = 640.dp

    /** 对话流的内容最大宽度（对话行比列表行更怕长，取更紧的一档）。 */
    val chatMaxWidth: Dp = 560.dp
}

/**
 * 宽屏下的水平居中 gutter：屏幕内容宽度超过 [maxContentWidth] 时返回
 * `(屏宽 − 内容宽) / 2`，使内容水平居中；否则回落标准页边距 [KibaDimens.gutter]。
 *
 * 用法：挂在 LazyColumn 的 contentPadding start/end 或独立输入行的 horizontal
 * padding 上，而不是容器固定 padding——后者会造出不参与滚动的死带。
 */
@Composable
fun kibaCenteredGutter(maxContentWidth: Dp = KibaAdaptive.listMaxWidth): Dp {
    val screen = LocalConfiguration.current.screenWidthDp.dp
    if (screen <= maxContentWidth) return KibaDimens.gutter
    return (screen - maxContentWidth) / 2
}
