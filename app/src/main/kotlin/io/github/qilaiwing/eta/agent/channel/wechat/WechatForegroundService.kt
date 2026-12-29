package io.github.qilaiwing.eta.agent.channel.wechat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.core.AndroidAgentLogger
import io.github.qilaiwing.eta.core.safeLogType
import io.github.qilaiwing.eta.ui.MainActivity

/**
 * 微信渠道的独立前台宿主：常驻通知保活长轮询进程（与本地 MCP 服务同一模式）。
 *
 * 类型为 specialUse：渠道由用户在设置页显式开启、通知明示运行状态并提供停止入口。
 * 轮询逻辑在 [WechatChannelHost]；本服务只负责前台状态，启动被系统拒绝时
 * 宿主退化为进程内轮询，不影响前台使用期间的收发。
 */
internal class WechatForegroundService : Service() {
    private var foregroundActive = false
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wechat_channel_title),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        ensureForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        ensureForeground()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (instance === this) instance = null
        foregroundActive = false
        super.onDestroy()
    }

    private fun ensureForeground() {
        if (foregroundActive) return
        try {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(this),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
            foregroundActive = true
        } catch (failure: RuntimeException) {
            AndroidAgentLogger.warn(
                "WeChat foreground service start failed: type=${failure.safeLogType()}",
            )
            stopSelf()
        }
    }

    companion object {
        internal const val CHANNEL_ID = "eta_wechat_channel_foreground"
        internal const val NOTIFICATION_ID = 21_990
        private const val BRAND_COLOR = 0xFF07C160.toInt()

        @Volatile
        private var instance: WechatForegroundService? = null

        fun start(context: Context): Boolean = try {
            context.applicationContext.startForegroundService(
                Intent(context, WechatForegroundService::class.java),
            )
            true
        } catch (failure: RuntimeException) {
            AndroidAgentLogger.warn(
                "WeChat foreground service rejected: type=${failure.safeLogType()}",
            )
            false
        }

        fun stop(context: Context) {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context, WechatForegroundService::class.java),
                )
            }
        }

        internal fun buildNotification(context: Context): Notification {
            val openIntent = Intent(context, MainActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            val openPending = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stopPending = PendingIntent.getBroadcast(
                context,
                NOTIFICATION_ID,
                Intent(context, WechatActionReceiver::class.java)
                    .setAction(WechatActionReceiver.ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(BRAND_COLOR)
                .setContentTitle(context.getString(R.string.wechat_fg_title))
                .setContentText(context.getString(R.string.wechat_fg_text))
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(
                    Notification.Action.Builder(
                        null,
                        context.getString(R.string.wechat_action_stop),
                        stopPending,
                    ).build(),
                )
                .build()
        }
    }
}

/** 常驻通知「停止」动作：停用渠道（持久化开关关闭），与设置页开关一致。 */
internal class WechatActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_STOP) {
            WechatChannelHost.setEnabled(context, enabled = false)
        }
    }

    companion object {
        const val ACTION_STOP = "io.github.qilaiwing.eta.wechat.ACTION_STOP"
    }
}

/** 开机 / 应用更新后按已保存开关恢复微信渠道。 */
internal class WechatBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> WechatChannelHost.ensureRunning(context)
        }
    }
}
