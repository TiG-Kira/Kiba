package com.kira.kiba.core.host

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.IBinder
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import android.app.Service
import com.kira.kiba.MainActivity

/**
 * 插件长任务进度前台服务（specialUse FGS）：
 *
 * 承载执行列表批量上传等长任务的常驻进度通知（Android LiveUpdate 通知）：
 * - **后台执行保活**：前台化抬升进程优先级——用户离开插件页 / 退到桌面 /
 *   锁屏期间执行协程不因后台限制被冻结或杀掉（执行协程本体挂在插件的
 *   进程级单例 scope，本服务只负责「不灭灯」）；
 * - **通知更新**：服务在跑时 [update] 经 intent 转发到服务内重发通知
 *   （id 与 startForeground 相同，直接覆盖）；服务不在跑（权限缺失 /
 *   启动失败）时退化为 [NotificationManager.notify] 普通知（IMPORTANCE_LOW 静默）；
 * - **specialUse**：批量执行保活无官方 FGS 类型，按 VPN 同款社区惯例用 specialUse。
 *
 * 前台化失败（通知权限被拒时 startForeground 会抛异常）由调用方降级处理，
 * 服务静默退出，不阻塞执行主链路。
 */
class ExtProgressService : Service() {

    companion object {
        private const val TAG = "ExtProgress"
        private const val CHANNEL_ID = "ext_task_progress"
        const val NOTIFICATION_ID = 4103

        const val ACTION_UPDATE = "com.kira.kiba.extprogress.ACTION_UPDATE"
        const val ACTION_STOP = "com.kira.kiba.extprogress.ACTION_STOP"

        /** 是否正在前台承载进度通知（通知更新路径选择用）。 */
        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context, title: String, text: String) {
            val intent = Intent(context, ExtProgressService::class.java)
            ContextCompat.startForegroundService(context, intent)
            // startForeground 的首帧通知在服务 onCreate 后发，这里不传 extras；
            // 首帧文本由紧随其后的 update() 提供。
        }

        fun update(context: Context, title: String, text: String, progress: Int, max: Int) {
            if (isRunning) {
                val intent = Intent(context, ExtProgressService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_TEXT, text)
                    putExtra(EXTRA_PROGRESS, progress)
                    putExtra(EXTRA_MAX, max)
                }
                ContextCompat.startForegroundService(context, intent)
            } else {
                // 降级路径：无前台服务（权限缺失 / 启动失败）——普通通知直发
                postNotification(context, buildNotification(context, title, text, progress, max))
            }
        }

        fun stop(context: Context) {
            if (isRunning) {
                runCatching {
                    context.startService(
                        Intent(context, ExtProgressService::class.java).apply { action = ACTION_STOP },
                    )
                }
            } else {
                // 无前台服务（降级通知路径）：直接撤通知
                runCatching {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.cancel(NOTIFICATION_ID)
                }
            }
        }

        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_PROGRESS = "progress"
        private const val EXTRA_MAX = "max"

        private fun buildNotification(
            context: Context,
            title: String,
            text: String,
            progress: Int,
            max: Int,
        ): Notification {
            val reopen = PendingIntent.getActivity(
                context,
                4103,
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(context.applicationInfo.icon)
                .setContentTitle(title)
                .setContentText(text)
                .setProgress(max, progress, max <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(reopen)
                .build()
        }

        private fun postNotification(context: Context, n: Notification) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, n)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "扩展任务执行进度", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Kiba 扩展插件长任务（批量执行等）的进度通知"
                setShowBadge(false)
                setSound(null, null)
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                // 首次 startForegroundService（无 action）也进这里：先前台化，
                // 之后 update intent 到达时覆盖同 id 通知
                enterForeground()
                if (intent?.action == ACTION_UPDATE) {
                    val n = buildNotification(
                        this,
                        intent.getStringExtra(EXTRA_TITLE) ?: "Kiba 扩展任务",
                        intent.getStringExtra(EXTRA_TEXT) ?: "",
                        intent.getIntExtra(EXTRA_PROGRESS, 0),
                        intent.getIntExtra(EXTRA_MAX, 0),
                    )
                    val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, n)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun enterForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(this, "Kiba 扩展任务", "执行中…", 0, 0),
                type,
            )
        } catch (e: Exception) {
            // 通知权限被拒（Android 13+ 未授予 POST_NOTIFICATIONS）时
            // startForeground 抛异常 → 前台化失败，静默退出（执行主链路不受影响）
            android.util.Log.w(TAG, "startForeground failed", e)
            stopSelf()
        }
    }

    override fun onDestroy() {
        isRunning = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
