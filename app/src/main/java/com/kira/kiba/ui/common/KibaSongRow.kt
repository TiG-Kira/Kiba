package com.kira.kiba.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import com.kira.kiba.ui.theme.KibaDimens
import com.kira.kiba.ui.theme.KibaType
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 歌曲列表行的统一骨架（舞萌 / 中二共用）。
 *
 * ## 容器口径
 * 列表主体是**卡片托底**（4.0 按用户反馈从扁平行改回）：每首歌一张圆角卡，
 * 有明确的点击区域与边界；行间 8dp 缝隙由列表的 spacedBy 提供。
 * 高级材质（柔光玻璃+/液态玻璃）开启时容器换 miuix-glass 的 `glassPanel`
 * （页面取景层采样折射），关闭时回落 miuix Card。
 *
 * ## 保留的东西
 * 封面（流派色描边）、SD/DX 贴图、难度等级徽章全部沿用原素材与原组件，
 * 本骨架只负责**摆位**：封面 56dp 定宽 → 右侧两行文字 + 一行徽章，高度自适应。
 *
 * @param cover        封面槽（调用方给 56dp 的 CoverFrame / ChuniCoverFrame）
 * @param trailing     标题行尾插槽（SD/DX 贴图）
 * @param meta         副标题（曲师 · 流派）
 * @param chips        难度徽章行（FlowRow 内自动换行）
 * @param onPositioned 行位置回调（曲目页用它上报卡片矩形给展开式转场）
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun KibaSongRow(
    cover: @Composable () -> Unit,
    title: String,
    meta: String,
    chips: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onPositioned: ((LayoutCoordinates) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    // Card / 玻璃面板托底：曲库是长列表，单张容器给每首歌一个明确的点击区域与圆角边界。
    // 高级材质下换 miuix-glass 的 glassPanel（页面取景层采样），关闭时回落 Card；
    // 点击 / 长按挂在容器自己的 modifier 上（Card 的 onClick 只有单击语义，
    // 长按必须自带 combinedClickable，按压反馈由 kibaPressScale 补）。
    val baseModifier = modifier
        .fillMaxWidth()
        .then(
            if (onPositioned != null) {
                Modifier.onGloballyPositioned { onPositioned(it) }
            } else {
                Modifier
            },
        )
        .kibaPressScale(interaction)
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            cover()
            Spacer(Modifier.width(KibaDimens.m))
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = KibaType.rowTitle,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    trailing?.invoke()
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = KibaType.rowMeta,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                chips()
            }
        }
    }
    if (glassControlsActive()) {
        Box(modifier = baseModifier.kibaGlassPanel(KibaDimens.radiusCard)) { rowContent() }
    } else {
        Card(modifier = baseModifier, cornerRadius = KibaDimens.radiusCard) { rowContent() }
    }
}

/**
 * 难度短标签：徽章里只放三四个字母，长名（Re:MASTER）放不下第二行时会被截断。
 * 详情页仍然用全名（[difficultyLabel]），列表这里只在颜色 + 缩写层面区分。
 */
fun difficultyShortLabel(type: com.kira.kiba.core.model.DifficultyType): String = when (type) {
    com.kira.kiba.core.model.DifficultyType.BASIC -> "BAS"
    com.kira.kiba.core.model.DifficultyType.ADVANCED -> "ADV"
    com.kira.kiba.core.model.DifficultyType.EXPERT -> "EXP"
    com.kira.kiba.core.model.DifficultyType.MASTER -> "MAS"
    com.kira.kiba.core.model.DifficultyType.REMASTER -> "ReM"
    else -> "UTG"
}
