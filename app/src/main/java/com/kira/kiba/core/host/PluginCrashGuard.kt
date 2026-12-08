package com.kira.kiba.core.host

import android.app.Application
import com.kira.kiba.MainActivity

/**
 * 插件崩溃兜底（全局未捕获异常处理器）：
 *
 * 1. 兜底成功（可归属到插件 + 可重启主界面）：
 *    记录崩溃 + 宿主侧持久禁用 + 摘除注册 → 重启 MainActivity（用户感知 =
 *    应用重启，再次进入 Kiba 弹窗提示哪个插件异常）→ 结束进程，不出现系统崩溃框。
 * 2. 兜底失败（无法归属 / 无法重启）：交回系统默认处理器正常闪退；
 *    若已归属，崩溃记录已落盘，下次进入 Kiba 仍会弹窗提示并保持自动禁用。
 *
 * 崩溃归属依据 [PluginLoader.pluginLoaders]：异常类型与栈帧类凡由某插件
 * DexClassLoader 定义，即判为该插件触发。
 */
object PluginCrashGuard {

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            val pluginId = runCatching { PluginLoader.crashedPluginId(e) }.getOrNull()
            if (pluginId != null) {
                // 记录 + 宿主侧禁用 + 摘除注册（弹窗在下次启动消费崩溃记录）
                runCatching { AppExtensions.markPluginCrashed(pluginId) }
                // 尝试阻止整体崩溃退出：重启主界面（CLEAR_TASK 清掉崩溃的组合树）
                val restarted = runCatching {
                    app.startActivity(
                        android.content.Intent(app, MainActivity::class.java).apply {
                            addFlags(
                                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK or
                                    android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
                            )
                        },
                    )
                    true
                }.getOrDefault(false)
                if (restarted) {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(10)
                }
            }
            // 兜底失败：走系统默认（闪退）；崩溃记录若已落盘则下次进入仍有提示
            previous?.uncaughtException(thread, e)
        }
    }
}
