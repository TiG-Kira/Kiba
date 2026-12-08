package com.kira.kiba.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kira.kiba.ui.material.LocalAdvancedMaterialEnabled
import com.kira.kiba.ui.navigation.LocalGlassDialogBackdrop
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.basic.DropdownItem

/**
 * 页面级玻璃控件调度层（4.0.3）。
 *
 * 「真·高级材质」开启时，页面上的 miuix 控件（按钮 / 输入框 / 卡片容器）换用
 * miuix-glass 的玻璃表面：`Modifier.glassPanel` 直接从取景层采样页面内容做折射，
 * 与顶栏 / 底栏共用同一条取样链（[LocalGlassDialogBackdrop] 在根 Scaffold 全页供给，
 * 内容 Box 无条件注册，柔光玻璃 / 液态玻璃两种风格下都可用）。关闭时回落标准
 * miuix 组件，观感与改动前一致。
 *
 * 边界（刻意不覆盖）：
 * - 弹层（KibaGlassDialog / KibaGlassBottomSheet）内部控件维持 miuix 原样——弹层
 *   自身已是玻璃材质（用户口径：Dialog 不动）。miuix 的 GlassCard / GlassDialogButton
 *   是给玻璃表面**内部**分组用的半透明填充，不采样 backdrop，与页面级玻璃不是一回事。
 * - 偏好行（SwitchPreference / ArrowPreference 等）维持原样；只有下拉选择行
 *   [OverlaySpinnerPreference] 有玻璃对应组件（miuix-glass 的 GlassDropdownPreference），
 *   见文件末尾的同名封装。
 *
 * 降级链：`LocalAdvancedMaterialEnabled` 为 false → 标准 miuix 组件；
 * 取景层缺失（预览层 / 转场快照）或运行时 shader 不支持 → 同样回落标准组件，
 * 不会出现「玻璃控件画在实底页面上」的错位感。
 */

/** 页面级玻璃控件的取样层；高级材质关闭时为 null，调度层据此回落标准组件。 */
@Composable
internal fun pageGlassBackdrop(): top.yukonga.miuix.kmp.blur.Backdrop? =
    if (LocalAdvancedMaterialEnabled.current) LocalGlassDialogBackdrop.current else null

/** 探针结果缓存：进程级，一次探测全局生效。 */
private val glassShaderProbe: Boolean by lazy {
    runCatching {
        if (android.os.Build.VERSION.SDK_INT < 33) return@lazy false
        // 与 miuix-glass glassEffect 同款的 AGSL 数组初始化器构造。部分设备的
        // SkSL 编译器（模拟器 SwiftShader、老版本 Skia）不支持数组初始化器，
        // 构造期直接抛 IllegalArgumentException——探测失败就禁用玻璃控件。
        android.graphics.RuntimeShader(
            """
            half4 main(float2 p) {
                const float2 kProbe[2] = float2[2](float2(0.0), float2(1.0));
                return half4(kProbe[0].x, kProbe[1].y, 0.0, 1.0);
            }
            """.trimIndent(),
        )
        true
    }.getOrDefault(false)
}

/**
 * AGSL 数组初始化器能力探针：miuix-glass 的玻璃 shader 依赖它，
 * 不支持的设备上任何玻璃表面都会在绘制期崩溃，必须整体禁用。
 */
fun glassShaderCapable(): Boolean = glassShaderProbe

/**
 * 玻璃分支总闸门：与 Termux Ultra HyperGlass 口径一致——只用「材质开 + 取景层
 * 可用 + miuix 自带 shader 能力判断」，**不套自建 AGSL 数组初始化器探针**。
 *
 * 自建探针 [glassShaderCapable] 曾在真机上误判（构造期抛异常但 miuix-glass 的
 * shader 实际能跑），把 Dialog / 菜单 / 控件的玻璃分支整条拦成回落态——用户实测
 * 「开了柔光玻璃+仍是默认」。TU 用同版本 miuix-glass 零探针即可正常运行。
 */
@Composable
internal fun glassControlsActive(): Boolean =
    pageGlassBackdrop() != null && isRuntimeShaderSupported()

/**
 * 玻璃面板修饰符：从页面取景层采样做折射，圆角与 Kiba 卡片一致。
 * 取样层缺失时原样返回（调用方应先判 [glassControlsActive]）。
 */
@Composable
internal fun Modifier.kibaGlassPanel(cornerRadius: Dp): Modifier {
    val backdrop = pageGlassBackdrop() ?: return this
    return glassPanel(
        backdrop = backdrop,
        shape = GlassShape(cornerRadius),
        fallback = Modifier.background(
            MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
            RoundedCornerShape(cornerRadius),
        ),
    )
}

/**
 * 按钮：高级材质下是玻璃胶囊（主色文字，HyperOS 玻璃按钮口径），
 * 关闭时原样回落 miuix [Button]。参数面与 miuix Button 对齐，调用点只换名字。
 */
@Composable
fun KibaButton(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColorsPrimary(),
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    if (glassControlsActive()) {
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = modifier
                .heightIn(min = ButtonDefaults.MinHeight)
                .kibaPressScale(interaction)
                .kibaGlassPanel(ButtonDefaults.CornerRadius)
                .clip(RoundedCornerShape(ButtonDefaults.CornerRadius))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.primary) {
                    content()
                }
            }
        }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors,
            content = content,
        )
    }
}

/**
 * 文字按钮：高级材质下是小型玻璃胶囊 + 主色文字；关闭时回落 miuix [TextButton]。
 */
@Composable
fun KibaTextButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    if (glassControlsActive()) {
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = modifier
                .heightIn(min = 36.dp)
                .kibaPressScale(interaction)
                .kibaGlassPanel(18.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = MiuixTheme.colorScheme.primary,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            )
        }
    } else {
        TextButton(text = text, modifier = modifier, enabled = enabled, onClick = onClick)
    }
}

/**
 * 输入框：高级材质下把 miuix [TextField]（背景透明）放进玻璃面板——玻璃由
 * glassPanel 提供，TextField 只负责文字 / 标签；关闭时原样回落 miuix [TextField]。
 * 参数面取自全站调用点的并集。
 */
@Composable
fun KibaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    useLabelAsPlaceholder: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    if (glassControlsActive()) {
        Box(modifier.kibaGlassPanel(TextFieldDefaults.CornerRadius)) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                label = label,
                useLabelAsPlaceholder = useLabelAsPlaceholder,
                enabled = enabled,
                singleLine = singleLine,
                maxLines = maxLines,
                keyboardOptions = keyboardOptions,
                visualTransformation = visualTransformation,
                colors = TextFieldDefaults.textFieldColors(
                    backgroundColor = Color.Transparent,
                    borderColor = Color.Transparent,
                ),
            )
        }
    } else {
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = label,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            enabled = enabled,
            singleLine = singleLine,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
        )
    }
}

/**
 * 下拉偏好行的玻璃调度（口径对齐 Termux Ultra 的 HyperGlass 同名封装）。
 *
 * miuix-glass 只提供 [GlassDropdownPreference]（items: List<String>），没有
 * GlassSpinnerPreference；Kiba 的 18 处 OverlaySpinnerPreference 条目全是纯文本
 * DropdownItem，因此这里做同名封装：高级材质开启（柔光玻璃+/液态玻璃）时转发
 * GlassDropdownPreference（玻璃展开动画 + backdrop 折射），否则原样回落 miuix
 * OverlaySpinnerPreference。
 *
 * 调用点只需把 import 从 `top.yukonga.miuix.kmp.preference.OverlaySpinnerPreference`
 * 换成 `com.kira.kiba.ui.common.OverlaySpinnerPreference`，使用方式不变。
 *
 * Kiba 的内容 Box 在两种材质下都注册了 miuix 取景层（KibaMainScreen 无条件
 * `.layerBackdrop`），故 backdrop 直接传 [pageGlassBackdrop]，不需要像 Termux Ultra
 * 在液态下传 null 兜底。
 *
 * ⚠️ 闸门刻意只用「材质开 + 取景层可用」，**不套 [glassShaderCapable] 探针**——与
 * Termux Ultra 的 HyperGlass 同名封装完全一致。探针只为页面级按钮 / 卡片的
 * glassPanel 绘制防崩而存在；下拉偏好行走的是 GlassDropdownPreference 的组件内动画，
 * 套探针会把真机上的玻璃动画一起误杀成回落态（用户实测：控件动画不是 glass 版）。
 */
@Composable
fun OverlaySpinnerPreference(
    items: List<DropdownItem>,
    selectedIndex: Int,
    title: String,
    summary: String? = null,
    modifier: Modifier = Modifier,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onSelectedIndexChange: (Int) -> Unit,
) {
    val backdrop = pageGlassBackdrop()
    if (backdrop != null) {
        GlassDropdownPreference(
            items = items.map { it.text },
            selectedIndex = selectedIndex,
            title = title,
            summary = summary,
            modifier = modifier,
            startAction = startAction,
            enabled = enabled,
            onSelectedIndexChange = onSelectedIndexChange,
            backdrop = backdrop,
        )
    } else {
        top.yukonga.miuix.kmp.preference.OverlaySpinnerPreference(
            items = items,
            selectedIndex = selectedIndex,
            title = title,
            summary = summary,
            modifier = modifier,
            startAction = startAction,
            enabled = enabled,
            onSelectedIndexChange = onSelectedIndexChange,
        )
    }
}
