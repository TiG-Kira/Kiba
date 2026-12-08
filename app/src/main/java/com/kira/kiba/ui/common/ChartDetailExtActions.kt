package com.kira.kiba.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.host.AppExtensions
import com.kira.kiba.core.host.AppExtensions.ExtChartDetail
import com.kira.kiba.core.host.AppExtensions.ExtChartOrigin
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 谱面详情页的插件动作区（展示类挂接点 [AppExtensions.Provider.chartDetailActions]）。
 *
 * 宿主只知道「有没有插件注册了动作」，不感知动作语义；点击时把当前谱面的
 * 中性上下文快照（[ExtChartDetail]）广播给全部插件，由插件自行接管后续流程。
 * 无插件注册动作时不渲染任何内容（与不装插件时完全一致）。
 *
 * @param origin 谱面来源分类（官方曲库 / Majdata 自制谱）
 * @param detail 点击时求值的谱面上下文快照（懒求值：仅在有动作可点时构造）
 */
@Composable
fun ChartDetailExtActions(
    origin: ExtChartOrigin,
    detail: () -> ExtChartDetail,
) {
    // 组合期快照读（注册发生在 Application.onCreate / 插件导入时，页面组合必然在其后；
    // 非响应式：插件启停后重进页面生效，与 toolboxEntries 等展示类挂接点口径一致）
    val actions = remember(origin) { AppExtensions.chartDetailActions(origin) }
    if (actions.isEmpty()) return

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = CardDefaults.InsideMargin,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            actions.forEachIndexed { index, action ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                TextButton(
                    text = action.title,
                    onClick = { AppExtensions.onChartDetailAction(action.id, detail()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
