package com.kira.kiba.ui.common

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 当前组合的页面是否为导航栈顶（且非预览层）。
 *
 * 大封面顶栏页用它在组合期自我约束：**只有栈顶页才允许写系统状态栏外观**
 * （`isAppearanceLightStatusBars`）。此前两个覆盖源都来自非栈顶的旧页：
 *
 * 1. push 新页时共享 `topAppBarState` 被 `resetTopBar()` 归零，旧页的折叠派生链
 *    随之变化 → 旧页写状态栏的 `LaunchedEffect` 重跑，覆盖新页已按封面设置的值；
 * 2. AnimatedContent 转场结束卸载旧页时，旧页 `onDispose` 把状态栏强制恢复成
 *    "主题默认"（亮色主题 = 深色图标），同样覆盖新页的封面取值。
 *
 * 两者叠加的表现正是：从曲目详情页点「播放乐曲」进入歌曲播放页，状态栏图标
 * 停在旧页/主题默认值，直到播放列表面板收窄再展开（播放页自己的 key 变化触发
 * 重跑）才恢复为按封面亮度取值。
 *
 * 由页面渲染调用处 provide（`KibaMainScreen` 的 AnimatedContent 内容层给
 * `target == (subStack.lastOrNull() ?: selectedTab)`，预测性返回预览层恒 false）；
 * 不在任何页面树内的覆盖层（播放页 sheet 等）落到默认 true，组合顺序又最末，
 * 写状态栏天然最后生效。
 */
val LocalPageIsTop = staticCompositionLocalOf { true }
