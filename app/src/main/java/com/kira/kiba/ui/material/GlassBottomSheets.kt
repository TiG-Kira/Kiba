package com.kira.kiba.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kira.kiba.ui.material.liquid.LocalLiquidBackdrop
import com.kira.kiba.ui.navigation.LocalGlassDialogBackdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.layout.SheetMotion
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 抽屉（BottomSheet）统一入口，与 [KibaGlassDialog] 同一套材质策略：
 *
 * - 「真·高级材质」关闭（或取景层缺失）→ miuix 原生 [OverlayBottomSheet]；
 * - 开启 → miuix-glass [GlassBottomSheet]，柔光玻璃折射（液态玻璃档同样走这条，
 *   miuix-glass 自带玻璃质感；Kyant0 液态的 BottomSheet 暂无对应实现）。
 *
 * 取景层复用弹层的 `LocalGlassDialogBackdrop`——它在根 Scaffold 提供、覆盖整页且
 * 不含抽屉自身宿主，玻璃采样不成环（与 [KibaGlassDialog] 同理）。
 *
 * @param show 是否显示
 * @param title 标题（顶部 header；null 时无 header）
 * @param onDismissRequest 点遮罩 / 返回键关闭
 * @param content 抽屉内容，参数为顶部 padding（progressiveBlur 时为 header 高度，否则 0）
 */
@Composable
fun KibaGlassBottomSheet(
    show: Boolean,
    title: String? = null,
    onDismissRequest: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val enabled = LocalAdvancedMaterialEnabled.current
    val glassBackdrop = LocalGlassDialogBackdrop.current
    val liquidBackdrop = LocalLiquidBackdrop.current
    // 混搭口径：底部弹层与对话框同类，跟「标题栏和对话框」区域材质
    val family = LocalTopBarDialogMaterial.current

    // 柔光：需要 miuix backdrop；液态：backdrop 形态不同，暂以 miuix glass 呈现，
    // 只要高级材质开启且存在任一可取景 backdrop 就用玻璃抽屉。
    // 闸门与 Termux Ultra 对齐：不套自建 AGSL 探针（真机误判会把玻璃抽屉拦成默认）。
    val canGlass = family != MaterialFamily.STANDARD && enabled &&
        (glassBackdrop != null || (family == MaterialFamily.LIQUID && liquidBackdrop != null))

    if (!canGlass || glassBackdrop == null) {
        OverlayBottomSheet(
            show = show,
            modifier = modifier,
            title = title,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
            motion = SheetMotion.Default,
            content = { content(PaddingValues()) },
        )
        return
    }

    GlassBottomSheet(
        onDismissRequest = onDismissRequest,
        show = show,
        backdrop = glassBackdrop,
        modifier = modifier,
        title = title,
        cornerRadius = miuixDialogCornerRadius(),
        enableWindowDim = true,
        dimColor = MiuixTheme.colorScheme.windowDimming,
        onDismissFinished = onDismissFinished,
        content = content,
    )
}
