package com.kira.kiba

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.OnBackInvokedDefaultInput
import androidx.navigationevent.setViewTreeNavigationEventDispatcherOwner
import com.kira.kiba.core.host.AppExtensions
import com.kira.kiba.core.utils.DeviceGrade
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.material.KibaGlassDialog
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import com.kira.kiba.ui.material.LocalAdvancedMaterialEnabled
import com.kira.kiba.ui.material.LocalDeviceTier
import com.kira.kiba.ui.material.LocalMaterialFamily
import com.kira.kiba.ui.material.LocalNavBarMaterial
import com.kira.kiba.ui.material.LocalTopBarActionMaterial
import com.kira.kiba.ui.material.LocalTopBarDialogMaterial
import com.kira.kiba.ui.material.MaterialFamily
import com.kira.kiba.ui.material.MaterialMix
import com.kira.kiba.ui.navigation.KibaMainScreen
import com.kira.kiba.ui.theme.KibaMotion
import com.kira.kiba.ui.theme.KibaTheme

/**
 * Kiba 主 Activity。
 *
 * navigationevent 装配（miuix OverlayDialog / 弹层的返回手势守门依赖）：
 * - 实现 [NavigationEventDispatcherOwner] 持有根派发器，并挂到 decorView 的 ViewTree 标签上，
 *   Compose 侧 `LocalNavigationEventDispatcherOwner` 向上查找即可获得；
 *   不装配时弹出任何 miuix 对话框都会抛
 *   `IllegalStateException: No NavigationEventDispatcher was provided`；
 * - 系统返回经 [OnBackInvokedDefaultInput] 喂给根派发器：有对话框时返回键关对话框，
 *   无对话框时走默认（结束 Activity）。
 */
class MainActivity : ComponentActivity(), NavigationEventDispatcherOwner {

    companion object {
        /** 媒体通知点正文 → 回到谱面预览页（ChartPlaybackService 塞入，转发给 ChartPreviewPlayer）。 */
        const val EXTRA_REOPEN_CHART_PREVIEW = "kiba.reopen.CHART_PREVIEW"

        /** 媒体通知点正文 → 回到乐曲播放页（SongPlaybackService 塞入，转发给 SongPlaybackController）。 */
        const val EXTRA_REOPEN_SONG_PLAYER = "kiba.reopen.SONG_PLAYER"
    }

    private val navEventDispatcher = NavigationEventDispatcher()

    override val navigationEventDispatcher: NavigationEventDispatcher
        get() = navEventDispatcher

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        forwardReopen(intent)
        // 显式 edge-to-edge：窗口不再被系统栏/键盘 resize，insets 统一交给 Compose 处理。
        // 修复「对话框弹输入法后与键盘之间出现大空白」：此前 opt-out e2e + adjustResize
        // 下窗口缩放与 WindowInsets.ime 双重避让，miuix 弹层的 imePadding 被叠加放大。
        enableEdgeToEdge()
        window.decorView.setViewTreeNavigationEventDispatcherOwner(this)
        navEventDispatcher.addInput(OnBackInvokedDefaultInput(onBackInvokedDispatcher))
        setContent {
            // 真·高级材质：开关状态来自偏好 + 设备评分门槛；风格由用户自选。
            // 这两项在设置页改动后走 Activity 重启落地，所以这里每次 onCreate 都是新值。
            val grade = remember { DeviceGrade.cachedOrEvaluate(this@MainActivity) }
            // 动画闸门：评分低于 15 分直接关掉装饰性动画（转场 / 折叠 / 按压反馈）。
            // 每次 onCreate 同步一次；设置页重新评分后由评分页再同步。
            remember(grade) { KibaMotion.syncFromScore(grade.total) }
            val family = remember { MaterialFamily.of(SpUtil.getMaterialFamily()) }
            // 混搭（MIX）：三个区域各自读配置；非混搭时三区域全部跟随全局 family。
            // 真高级材质关闭（或评分不达标）时统一回落 SOFT——= 未开启高级材质的
            // 原生控件路径，消费点（顶栏 / 弹层 / 导航栏 / 迷你条）无需重复判断开关。
            val mix = remember { MaterialMix.current() }
            val advancedOn = remember(grade) {
                SpUtil.isAdvancedMaterialEnabled() && grade.total >= DeviceGrade.PASS_SCORE
            }
            // 非混搭（LIQUID / SOFT）时三区域统一跟随全局 family——这是液态玻璃能否生效的关键：
            // 之前三区域在「非混搭」分支一律回落 SOFT，导致选「液态玻璃」与「柔光玻璃+」
            // 观感完全相同（严重回归）。仅当真高级材质关闭 / 评分不达标时才统一回落 SOFT
            // （= 未开启高级材质的原生控件路径）。
            val zoneFamily = if (advancedOn) family else MaterialFamily.SOFT
            val zoneTopBarDialog =
                if (zoneFamily == MaterialFamily.MIX) mix.topBarDialog else zoneFamily
            val zoneTopBarAction =
                if (zoneFamily == MaterialFamily.MIX) mix.topBarAction else zoneFamily
            val zoneNavBar =
                if (zoneFamily == MaterialFamily.MIX) mix.navBar else zoneFamily
            val materialEnabled = advancedOn
            CompositionLocalProvider(
                LocalAdvancedMaterialEnabled provides materialEnabled,
                LocalMaterialFamily provides family,
                LocalTopBarDialogMaterial provides zoneTopBarDialog,
                LocalTopBarActionMaterial provides zoneTopBarAction,
                LocalNavBarMaterial provides zoneNavBar,
                LocalDeviceTier provides grade.tier,
                // 4.3.5 曲库国服主题开关：与真·高级材质解耦，但动态背景门槛 75 分。
                com.kira.kiba.ui.material.SongTheme.LocalEnabled provides
                    (SpUtil.isSongThemeBgEnabled() &&
                        grade.total >= com.kira.kiba.core.utils.DeviceGrade.DYNAMIC_BG_SCORE),
            ) {
                KibaTheme {
                    KibaMainScreen()

                    // ── 插件崩溃提示：上次会话有插件触发崩溃（兜底未拦住闪退时也生效）──
                    // 启动即消费崩溃记录，弹窗告知哪个插件异常并已自动禁用；
                    // 插件仍保持宿主侧禁用（设置 → 插件可手动重新启用 / 卸载）。
                    val crashedPluginId = remember {
                        AppExtensions.consumeCrashedPlugin()
                    }
                    var showCrashDlg by remember {
                        mutableStateOf(crashedPluginId != null)
                    }
                    if (showCrashDlg && crashedPluginId != null) {
                        val pluginName = AppExtensions.pluginDisplayName(crashedPluginId)
                        KibaGlassDialog(
                            show = true,
                            title = "插件异常",
                            summary = "「$pluginName」在运行中触发崩溃，已自动禁用。" +
                                "可在 设置 → 插件 中重新启用，或卸载该插件。",
                            onDismissRequest = { showCrashDlg = false },
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Spacer(Modifier.weight(1f))
                                TextButton(
                                    text = "知道了",
                                    onClick = { showCrashDlg = false },
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // 通知点正文回到预览页时 App 已在跑：单顶栈路由到此
        forwardReopen(intent)
    }

    private fun forwardReopen(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REOPEN_CHART_PREVIEW, false) == true) {
            com.kira.kiba.ui.songdetail.ChartPreviewPlayer.requestReopen()
        }
        if (intent?.getBooleanExtra(EXTRA_REOPEN_SONG_PLAYER, false) == true) {
            com.kira.kiba.core.playback.SongPlaybackController.requestReopen()
        }
    }

    override fun onDestroy() {
        navEventDispatcher.dispose()
        super.onDestroy()
    }
}
