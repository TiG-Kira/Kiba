package com.kira.kiba.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.kira.kiba.core.host.AppExtensions
import com.kira.kiba.core.host.AppExtensions.ExtChartDetail
import com.kira.kiba.core.model.GameType
import com.kira.kiba.ui.icon.PluginEntryIcons
import top.yukonga.miuix.kmp.preference.ArrowPreference

/**
 * 插件入口统一渲染出口：**宿主不预留任何按位置专用的挂接点**，只消费插件一次性申报的
 * [AppExtensions.entryRequests]，按 [placement] 过滤后在申请的位置渲染。
 *
 * - 图标：取插件申请的 [AppExtensions.ExtEntry.iconKey]，经 [PluginEntryIcons] 解析后作为
 *   `startAction` 显示；未申请 / 旧插件读到空串时回退默认插件图标。宿主不按 entry.id 做特例。
 * - 点击：统一走 [AppExtensions.onEntryClick]，把 id + placement + 可选谱面上下文广播给插件。
 * - 无插件申请该位置时不渲染任何内容，与不装插件时完全一致。
 *
 * 本函数只渲染条目行（供调用方塞进已有的 [KibaPanel] 分组）；需要独立卡片的场景用
 * [PluginEntryCard]。
 *
 * @param placement [AppExtensions.ExtEntryPlacement] 中的位置常量
 * @param game 当前游戏（入口申请与点击都带此上下文）
 * @param detail 谱面详情位置传入的上下文快照（懒求值）；其余位置为 null
 */
@Composable
fun PluginEntryRows(
    placement: String,
    game: GameType,
    modifier: Modifier = Modifier,
    detail: (() -> ExtChartDetail)? = null,
) {
    // 组合期快照读：注册在 Application.onCreate / 导入时完成，页面组合必然在其后；
    // 非响应式（与插件启停后重进页面生效的既有口径一致）。
    val entries = remember(placement, game) {
        AppExtensions.entryRequests(game).filter { it.placement == placement }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        entries.forEach { entry ->
            val icon = PluginEntryIcons.resolve(entry.iconKey)
            ArrowPreference(
                title = entry.title,
                summary = entry.summary,
                enabled = entry.enabled,
                startAction = {
                    ColoredPrefIcon(
                        icon = icon.first,
                        tint = icon.second,
                    )
                },
                onClick = {
                    AppExtensions.onEntryClick(
                        id = entry.id,
                        placement = placement,
                        game = game,
                        detail = detail?.invoke(),
                    )
                },
            )
        }
    }
}

/** [PluginEntryRows] 的独立卡片形态（谱面详情等位置无现成分组容器时使用）。 */
@Composable
fun PluginEntryCard(
    placement: String,
    game: GameType,
    modifier: Modifier = Modifier,
    detail: (() -> ExtChartDetail)? = null,
) {
    val entries = remember(placement, game) {
        AppExtensions.entryRequests(game).filter { it.placement == placement }
    }
    if (entries.isEmpty()) return
    KibaPanel(modifier = modifier) {
        PluginEntryRows(placement = placement, game = game, detail = detail)
    }
}
