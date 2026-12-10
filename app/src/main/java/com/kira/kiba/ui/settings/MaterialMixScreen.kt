package com.kira.kiba.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.common.ColoredPrefIcon
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.OverlaySpinnerPreference
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.material.MaterialFamily
import com.kira.kiba.ui.material.MaterialMix
import com.kira.kiba.ui.material.restartMainActivity
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 混搭材质配置页（设置 → 材质 → 材质风格「混搭」→「配置混搭材质」）。
 *
 * 三个修改点各自独立选择柔光玻璃+ / 液态玻璃：
 * - **标题栏和对话框**：顶栏本体 + 对话框 / 底部弹层等弹层控件；
 * - **标题栏按钮**：顶栏上的操作按钮（液态圆钮 vs 柔光玻璃 / 裸图标）；
 * - **导航栏**：底部导航栏、迷你条（正在播放状态卡）与导航栏收窄态控件
 *   （迷你条与导航栏同栈，跟随同一材质避免半边底栏拼缝）。
 *
 * 每次改动写 SpUtil 后立即 Activity 重启落地（三区域是全局 CompositionLocal，
 * 重启最干净，与全局材质风格切换同口径）。
 */
@Composable
fun MaterialMixScreen(
    scrollBehavior: ScrollBehavior,
) {
    val context = LocalContext.current
    var mix by remember { mutableStateOf(MaterialMix.current()) }

    // 单个区域的选择器：改动即写盘 + 重启（重启后会回到主屏，与全局风格切换一致）
    @Composable
    fun zoneSpinner(
        title: String,
        summary: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        tint: KibaIconTint,
        current: MaterialFamily,
        onPick: (MaterialFamily) -> Unit,
    ) {
        val options = listOf(MaterialFamily.SOFT, MaterialFamily.LIQUID)
        OverlaySpinnerPreference(
            items = options.map { DropdownItem(text = it.label) },
            selectedIndex = options.indexOf(current).coerceAtLeast(0),
            title = title,
            summary = summary,
            startAction = { ColoredPrefIcon(icon = icon, tint = tint) },
            onSelectedIndexChange = { index ->
                val picked = options.getOrNull(index) ?: return@OverlaySpinnerPreference
                if (picked == current) return@OverlaySpinnerPreference
                onPick(picked)
            },
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "mix_title") { SectionTitle("配置混搭材质") }
            item(key = "mix_card") {
                KibaPanel {
                    zoneSpinner(
                        title = "标题栏和对话框",
                        summary = mix.topBarDialog.summary,
                        icon = MiuixIcons.Notes,
                        tint = KibaIconTint.PURPLE,
                        current = mix.topBarDialog,
                        onPick = {
                            SpUtil.setMaterialMixZone("topbar_dialog", it.name)
                            mix = mix.copy(topBarDialog = it)
                            context.restartMainActivity()
                        },
                    )
                    zoneSpinner(
                        title = "标题栏按钮",
                        summary = mix.topBarAction.summary,
                        icon = MiuixIcons.Notes,
                        tint = KibaIconTint.CYAN,
                        current = mix.topBarAction,
                        onPick = {
                            SpUtil.setMaterialMixZone("topbar_action", it.name)
                            mix = mix.copy(topBarAction = it)
                            context.restartMainActivity()
                        },
                    )
                    zoneSpinner(
                        title = "导航栏",
                        summary = "含迷你条状态卡与收窄态控件 · ${mix.navBar.summary}",
                        icon = MiuixIcons.AutoDashboard,
                        tint = KibaIconTint.ORANGE,
                        current = mix.navBar,
                        onPick = {
                            SpUtil.setMaterialMixZone("navbar", it.name)
                            mix = mix.copy(navBar = it)
                            context.restartMainActivity()
                        },
                    )
                }
            }
            item(key = "mix_note") {
                SectionTitle("说明")
            }
            item(key = "mix_note_card") {
                KibaPanel {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "迷你条（正在播放状态卡）与导航栏收窄态跟随「导航栏」材质——两者同处底栏栈，统一材质避免半边底栏出现两种材质的拼缝。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "三个区域全部选同一种时观感与整体统一一致；想回到整体统一，直接在设置页把材质风格切回对应档位即可。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "改动立即生效（应用会重启一次以应用全局材质）。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}
