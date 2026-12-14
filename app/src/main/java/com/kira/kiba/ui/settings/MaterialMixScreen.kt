package com.kira.kiba.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.kira.kiba.ui.common.KibaButton
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.KibaTextButton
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
 * 三个修改点各自独立选择材质：
 * - **标题栏和对话框**：顶栏本体 + 对话框 / 底部弹层等弹层控件；
 *   额外支持「标准 miuix」——顶栏与弹层回退原生质感，但顶栏按钮仍按「标题栏按钮」
 *   区域材质渲染柔光 / 液态，两者解耦；全局渐隐+模糊同步降级为纯渐隐以匹配观感。
 * - **标题栏按钮**：顶栏上的操作按钮（液态圆钮 vs 柔光玻璃 / 裸图标）；
 * - **导航栏**：底部导航栏、迷你条（正在播放状态卡）与导航栏收窄态控件
 *   （迷你条与导航栏同栈，跟随同一材质避免半边底栏拼缝）。
 *
 * v4.2.19：选择改为**草稿态**——改动只更新本地 [draft]，不写盘、不重启；
 * 三个区域都确认后点「应用」才一次性写入 SpUtil 并重启 Activity；「放弃更改」恢复原值。
 */
@Composable
fun MaterialMixScreen(
    scrollBehavior: ScrollBehavior,
) {
    val context = LocalContext.current
    // 进入页面时的已保存配置（只读基准）——用于变更检测与「放弃更改」。
    val saved = remember { MaterialMix.current() }
    // 本地草稿：选择器只改它，不立即落地。
    var draft by remember { mutableStateOf(saved) }
    val dirty = draft != saved

    // 单个区域的选择器：改动只更新草稿，不写盘、不重启。
    @Composable
    fun zoneSpinner(
        title: String,
        summary: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        tint: KibaIconTint,
        current: MaterialFamily,
        options: List<MaterialFamily>,
        onPick: (MaterialFamily) -> Unit,
    ) {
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
                        summary = draft.topBarDialog.summary,
                        icon = MiuixIcons.Notes,
                        tint = KibaIconTint.PURPLE,
                        current = draft.topBarDialog,
                        // 标准 miuix 只在本区域可选：偏爱标准顶栏但保留高级按钮 / 导航栏的用户。
                        options = listOf(
                            MaterialFamily.SOFT,
                            MaterialFamily.LIQUID,
                            MaterialFamily.STANDARD,
                        ),
                        onPick = { draft = draft.copy(topBarDialog = it) },
                    )
                    zoneSpinner(
                        title = "标题栏按钮",
                        summary = draft.topBarAction.summary,
                        icon = MiuixIcons.Notes,
                        tint = KibaIconTint.CYAN,
                        current = draft.topBarAction,
                        options = listOf(MaterialFamily.SOFT, MaterialFamily.LIQUID),
                        onPick = { draft = draft.copy(topBarAction = it) },
                    )
                    zoneSpinner(
                        title = "导航栏",
                        summary = "含迷你条状态卡与收窄态控件 · ${draft.navBar.summary}",
                        icon = MiuixIcons.Tune,
                        tint = KibaIconTint.ORANGE,
                        current = draft.navBar,
                        options = listOf(MaterialFamily.SOFT, MaterialFamily.LIQUID),
                        onPick = { draft = draft.copy(navBar = it) },
                    )
                }
            }
            item(key = "mix_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KibaButton(
                        modifier = Modifier.weight(1f),
                        enabled = dirty,
                        onClick = {
                            // 三个区域一次性落地（单事务），再重启 Activity 应用全局材质。
                            SpUtil.setMaterialMix(draft)
                            context.restartMainActivity()
                        },
                    ) { Text(text = if (dirty) "应用（3 项）" else "已应用") }
                    KibaTextButton(
                        text = "放弃更改",
                        enabled = dirty,
                        onClick = { draft = saved },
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
                            text = "选择后请先点「应用」，三个区域会一起生效（应用会重启一次）。点「放弃更改」恢复到进入本页时的配置。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "「标题栏和对话框」选「标准 miuix」时：顶栏与弹层回退原生质感，但顶栏按钮仍按「标题栏按钮」区域渲染柔光 / 液态玻璃；全局渐隐+模糊同步降为纯渐隐，匹配标准状态栏观感。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(8.dp))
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
                    }
                }
            }
        }
    }
}
