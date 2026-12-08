package com.kira.kiba.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kira.kiba.ui.theme.KibaDimens
import com.kira.kiba.ui.theme.KibaShapes
import com.kira.kiba.ui.theme.KibaType
import com.kira.kiba.ui.theme.kibaWash
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * Kiba 4.0 的容器与信息单元。
 *
 * 这一层只做「版式」，不接管任何业务状态：颜色全部来自 miuix colorScheme，
 * 间距 / 圆角来自 [KibaDimens]，字阶来自 [KibaType]。
 * 舞萌原生素材（评级 / 连击 / 同步 / SD·DX / 难度徽章）不放这里——它们各有自己的文件，
 * 且必须保持游戏本体口径。
 */

/**
 * 分组标题（眉标）：左侧一道 3dp 主色短竖条 + 11sp 眉标文字。
 *
 * 比原来那行「灰色小字」更有结构感：竖条给视觉一个落点，标题与下方卡片形成
 * 「标签 → 内容」的阅读关系，而不用给每张卡加边框。83 处调用点全靠这一处统一。
 *
 * @param trailing 行尾附注（条目数、状态），右对齐、同色降一档
 */
@Composable
fun KibaGroupHeader(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 11.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.72f)),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            style = KibaType.eyebrow,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            Text(
                text = trailing,
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
            )
        }
    }
}

/**
 * 标准分组容器：miuix Card + 4.0 圆角（18dp）。
 *
 * 不传 insideMargin——miuix 的 preference 行自带内边距，再叠一层会把行挤窄。
 * 只接受整块点击（[onClick]），需要逐行点击就在内容里各自挂。
 */
@Composable
fun KibaPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (glassControlsActive()) {
        // 玻璃面板：页面取景层采样（glassPanel），按压反馈用 kibaPressScale 补
        // （miuix Card 的 Sink 只在 Card 里生效）。
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.kibaPressScale(interaction)
                    } else {
                        Modifier
                    },
                )
                .kibaGlassPanel(KibaDimens.radiusCard)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            Column { content() }
        }
        return
    }
    if (onClick != null) {
        Card(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = KibaDimens.radiusCard,
            onClick = onClick,
            pressFeedbackType = PressFeedbackType.Sink,
        ) {
            content()
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = KibaDimens.radiusCard,
        ) {
            content()
        }
    }
}

/**
 * 数据小块：标签在上、数值在下，可选一段补充说明。
 *
 * 用在主视觉卡里的「Best 35 / Best 15」这类并排指标，也用于设置页顶部概览。
 * 背景是 4% 的中性 wash——不抢主视觉大数字，但能把两块数字分开。
 *
 * ⚠️ 并排摆放必须用 [KibaStatRow]，不要自己写 `Row { ... weight(1f) ... }`：
 * 数字与中文的行盒高度不同（CJK 字形 ascent/descent 更高），等宽但不等高，
 * 三块并排会一眼看出「中间那块高一点」。见 [KibaStatRow] 的高度对齐做法。
 */
@Composable
fun KibaStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    caption: String? = null,
    onDark: Boolean = false,
) {
    val labelColor = if (onDark) {
        MiuixTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val valueColor = accent ?: if (onDark) {
        MiuixTheme.colorScheme.onPrimary
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Column(
        modifier = modifier
            .clip(KibaShapes.tile)
            .background(
                if (onDark) {
                    MiuixTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
                } else {
                    MiuixTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                },
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(text = label, style = KibaType.caption, color = labelColor)
        Spacer(Modifier.height(2.dp))
        Text(text = value, style = KibaType.statValue, color = valueColor)
        if (caption != null) {
            Spacer(Modifier.height(1.dp))
            Text(
                text = caption,
                style = KibaType.caption,
                color = labelColor.copy(alpha = 0.85f),
            )
        }
    }
}

/**
 * 并排数据块容器：**先按最小固有高度定行高，再让每块填满**，保证等宽又等高。
 *
 * 单纯 `Row { weight(1f) }` 只对齐宽度：中文标签（"材质"）与数字（"3.9.6"）的行盒
 * 不一样高，三块并排时中间那块会高出 6~8px，肉眼一眼能看出来（实测 75 / 81 / 75）。
 * `height(IntrinsicSize.Min)` 把行高钉成「最高那块的自然高度」，配合子项 `fillMaxHeight()`
 * 即可对齐；不要改成固定 dp，系统字体放大后会裁字。
 *
 * 用法：子项 modifier 传 `Modifier.weight(1f).fillMaxHeight()`。
 */
@Composable
fun KibaStatRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(KibaDimens.s),
        content = content,
    )
}

/** 圆角方块图标：彩色 wash 底 + 语义色图标，用于入口卡 / 快捷动作。 */
@Composable
fun KibaIconBubble(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    iconSize: Dp = 19.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size / 3))
            .background(kibaWash(tint, strong = true)),
        contentAlignment = Alignment.Center,
    ) {
        top.yukonga.miuix.kmp.basic.Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * 状态胶囊：一句话 + 语义色。
 * 与 [InfoPill] 的区别是它承载「状态」（成功 / 失败 / 进行中），带色点。
 */
@Composable
fun KibaStatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (filled) kibaWash(color, strong = true) else Color.Transparent)
            .padding(horizontal = if (filled) 8.dp else 0.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * 快捷动作格：图标 + 标题 + 一句副文，整块可点。
 * 用在账户页 / 设置页的「下一步干什么」引导区（横向 2~3 个）。
 */
@Composable
fun KibaActionTile(
    title: String,
    caption: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier,
        cornerRadius = KibaDimens.radiusCard,
        onClick = onClick,
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            KibaIconBubble(icon = icon, tint = tint, size = 32.dp, iconSize = 18.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = KibaType.rowTitle,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = caption,
                style = KibaType.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 2,
            )
        }
    }
}

/** 行内动作小按钮（文字型）：用于卡内「去登录 / 重试」这类次级操作。 */
@Composable
fun KibaInlineAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(kibaWash(color, strong = true))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
