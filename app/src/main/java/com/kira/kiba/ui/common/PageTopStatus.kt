package com.kira.kiba.ui.common

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 当前组合的页面是否仍是导航栈顶（且非预览层）——以「可实时查询」的 lambda 形式提供。
 *
 * 大封面顶栏页用它在状态栏 effect 重启时自我约束：**只有栈顶页才允许写系统状态栏
 * 外观**（`isAppearanceLightStatusBars`）。
 *
 * 为什么必须是 lambda 而不是快照 Boolean：AnimatedContent 转场期间 outgoing（旧）页
 * 仍以进入时的 target 组合，其 CompositionLocal 值被冻结在「进入时是栈顶 = true」。
 * popPage 里的 barCollapse.expand() 改变共享 topAppBarState，会让旧页封面顶栏重组、
 * 状态栏 effect 重启；若此时读到的是冻结的 true，旧页会按封面白字覆盖掉刚由顶层兜底
 * 写入的主题默认色（表现：歌曲详情返回曲库后状态栏卡在白字，不跟随亮暗主题）。
 * 改成 lambda 后，effect 重启时实时读取当前 subStack 判断「我还是不是栈顶」，旧页
 * 失权即放弃写入，恢复职责稳定落在 KibaMainScreen 顶层兜底。
 *
 * lambda 由页面渲染调用处 provide（KibaMainScreen 的 AnimatedContent 内容层给
 * `{ target == (subStack.lastOrNull() ?: selectedTab) }`，预测性返回预览层恒 `{ false }`）；
 * 不在任何页面树内的覆盖层（播放页 sheet 等）落到默认 `{ true }`，组合顺序又最末，
 * 写状态栏天然最后生效。
 */
val LocalPageIsTop = staticCompositionLocalOf<() -> Boolean> { { true } }
