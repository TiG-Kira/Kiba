package com.kira.kiba.ui.common

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassPopup
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor

/**
 * 菜单类弹层的玻璃调度层（4.0.4）。
 *
 * 口径（用户定案）：「真·高级材质」开启（柔光玻璃+ / 液态玻璃）时——
 * - 所有**菜单类**弹层换 [GlassPopup]（边显示缘展开 + backdrop 折射）；
 * - 所有**顶栏按钮菜单**换 [GlassTransformPopup]（从按钮矩形形变展开；带级联
 *   子菜单的用 [GlassIconDropdownMenu]，其内部就是 GlassTransformPopup）。
 * 关闭高级材质 / 运行时 shader 不支持时，原样回落 miuix 的 Overlay 系弹层。
 *
 * ## 为什么必须经过根全屏宿主 [LocalKibaGlassPopupHost]
 * miuix-glass 的弹层（GlassPopupSurface）是**原地渲染**：自带 `fillMaxSize` 的
 * 全窗口点击消失层 + 以窗口坐标定位面板的自定义 Layout。放进小容器（列表项、
 * 1dp 锚点 Box）会让消失层和面板被裁剪、错位——必须挂在铺满窗口的 BoxScope 里。
 * 根 Scaffold 的内容 Box（注册取景层那只）在 KibaMainScreen 里 provide 本地；
 * 预测性返回预览层不 provide，玻璃弹层自动回落 Overlay 系。
 */

/**
 * 玻璃弹层的全屏宿主：KibaMainScreen 根内容 Box provide 自己的 BoxScope。
 * null 时（预览层等）玻璃分支不可用，调度层回落 Overlay 系弹层。
 */
val LocalKibaGlassPopupHost = staticCompositionLocalOf<BoxScope?> { null }

/**
 * 顶栏按钮的玻璃菜单锚点：玻璃分支激活时返回可用的 [GlassPopupAnchor]
 * （配合 [Modifier.kibaGlassMenuAnchor] 挂在按钮上上报矩形），否则 null。
 */
@Composable
fun rememberGlassMenuAnchor(): GlassPopupAnchor? {
    val anchor = rememberGlassPopupAnchor()
    return if (glassControlsActive()) anchor else null
}

/** 挂在顶栏按钮上上报锚点矩形；anchor 为 null（玻璃分支未激活）时原样返回。 */
fun Modifier.kibaGlassMenuAnchor(anchor: GlassPopupAnchor?): Modifier =
    if (anchor != null) glassPopupAnchor(anchor, 24.dp) else this

/** 顶栏平铺菜单项（显示方式选择器这类单选小菜单用）。 */
data class KibaMenuItem(
    val text: String,
    val icon: ImageVector? = null,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * 顶栏按钮的级联技能菜单：玻璃分支走 GlassIconDropdownMenu（内部即 TransformPopup）。
 *
 * 回落内容由调用方以 [fallback] 提供（1dp 锚点 Box + OverlayCascadingListPopup）：
 * 玻璃弹层要挂根全屏宿主、Overlay 弹层要挂页面内的小锚点，两者布局上下文不同，
 * 只能由调用方就地组装。**决策必须收敛在本函数**——调用方不得自己再写一份
 * `if (anchor == null) { Overlay... }`，否则 anchor 为空时两处同时渲染弹出两个菜单。
 */
@Composable
fun KibaCascadingMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    anchor: GlassPopupAnchor?,
    entries: List<DropdownEntry>,
    collapseOnSelection: Boolean = true,
    fallback: @Composable () -> Unit = {},
) {
    val host = LocalKibaGlassPopupHost.current
    if (anchor != null && host != null && glassControlsActive()) {
        with(host) {
            GlassIconDropdownMenu(
                show = show,
                onDismissRequest = onDismissRequest,
                anchor = anchor,
                anchorContent = {},
                entries = entries,
                backdrop = pageGlassBackdrop(),
                collapseOnSelection = collapseOnSelection,
            )
        }
    } else {
        fallback()
    }
}

/**
 * 顶栏按钮的平铺菜单：玻璃分支走 GlassTransformPopup + GlassPopupItem。
 * 同 [KibaCascadingMenu]：回落由调用方以 [fallback] 提供，决策只在此处做一次。
 */
@Composable
fun KibaTopBarMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    anchor: GlassPopupAnchor?,
    items: List<KibaMenuItem>,
    fallback: @Composable () -> Unit = {},
) {
    val host = LocalKibaGlassPopupHost.current
    if (anchor != null && host != null && glassControlsActive()) {
        with(host) {
            GlassTransformPopup(
                show = show,
                onDismissRequest = onDismissRequest,
                anchor = anchor,
                backdrop = pageGlassBackdrop(),
                anchorContent = {},
            ) {
                items.forEach { item ->
                    GlassPopupItem(
                        text = item.text,
                        onClick = item.onClick,
                        icon = item.icon,
                        selected = item.selected,
                    )
                }
            }
        }
    } else {
        fallback()
    }
}

/**
 * 歌曲长按菜单的玻璃分支：GlassPopup（边显示缘展开）+ GlassPopupItem。
 * 锚点矩形取自卡片（窗口坐标 boundsInWindow）；玻璃分支未激活 / 矩形缺失时
 * 调用方应走 OverlayListPopup 回落（[SongCardMenuHost] 已封装判断）。
 */
@Composable
internal fun KibaSongCardGlassMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    anchorRect: Rect,
    actions: List<SongCardMenuAction>,
) {
    val host = LocalKibaGlassPopupHost.current ?: return
    if (anchorRect == Rect.Zero) return
    with(host) {
        GlassPopup(
            show = show,
            onDismissRequest = onDismissRequest,
            anchorBounds = anchorRect,
            backdrop = pageGlassBackdrop(),
        ) {
            actions.forEach { action ->
                GlassPopupItem(
                    text = action.text,
                    onClick = action.onClick,
                    icon = action.icon,
                )
            }
        }
    }
}

/** 卡片矩形持有器：玻璃长按菜单的锚点。非响应式——菜单组装时才读，滚动中不触发重组。 */
class GlassMenuAnchorRect {
    var rect: Rect = Rect.Zero
}

@Composable
fun rememberGlassMenuAnchorRect(): GlassMenuAnchorRect = remember { GlassMenuAnchorRect() }
