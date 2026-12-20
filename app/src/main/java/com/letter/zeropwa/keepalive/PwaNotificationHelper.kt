package com.letter.zeropwa.keepalive

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.letter.zeropwa.R
import com.letter.zeropwa.shortcut.PwaShortcutManager
import com.letter.zeropwa.ui.main.MainActivity
import java.io.File

data class KeepAliveSessionInfo(
    val pwaId: Long,
    val appName: String,
    val iconPath: String?
)

/**
 * 后台保活通知与网页通知的统一构建/权限状态管理。
 */
object PwaNotificationHelper {
    const val CHANNEL_KEEP_ALIVE = "zero_pwa_keep_alive"
    const val CHANNEL_WEB_NOTIFICATIONS = "zero_pwa_web_notifications"
    const val KEEP_ALIVE_NOTIFICATION_ID = 0x5A4B
    const val WEB_NOTIFICATION_ID = 0x5A4C

    private const val PREFS_NAME = "zero_pwa_notifications"
    private const val KEY_PERMISSION_DENIED = "web_notification_permission_denied"
    private const val REQUEST_CODE_KEEP_ALIVE_CONTENT = 0x5A4D
    private const val REQUEST_CODE_KEEP_ALIVE_STOP = 0x5A4E
    private const val REQUEST_CODE_WEB_CONTENT = 0x5A4F

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        if (manager.getNotificationChannel(CHANNEL_KEEP_ALIVE) == null) {
            val channel = NotificationChannel(
                CHANNEL_KEEP_ALIVE,
                context.getString(R.string.keepalive_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.keepalive_notification_channel_desc)
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }

        if (manager.getNotificationChannel(CHANNEL_WEB_NOTIFICATIONS) == null) {
            val channel = NotificationChannel(
                CHANNEL_WEB_NOTIFICATIONS,
                context.getString(R.string.web_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.web_notification_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun isNotificationRuntimePermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        return try {
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                isNotificationRuntimePermissionGranted(context)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 与浏览器 Notification.permission 对齐：
     * - granted：当前可以直接发布通知；
     * - default：Android 13+ 尚未请求过运行时权限；
     * - denied：用户/系统已禁止通知。
     */
    fun getWebNotificationPermission(context: Context): String {
        if (canPostNotifications(context)) return "granted"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isNotificationRuntimePermissionGranted(context)) {
            val deniedBefore = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_PERMISSION_DENIED, false)
            return if (deniedBefore) "denied" else "default"
        }
        return "denied"
    }

    fun recordNotificationPermissionResult(context: Context, granted: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMISSION_DENIED, !granted)
            .apply()
    }

    fun buildKeepAliveNotification(context: Context, sessions: List<KeepAliveSessionInfo>): Notification {
        ensureChannels(context)
        val names = sessions.map { it.appName }.filter { it.isNotBlank() }.distinct()
        val title = context.getString(R.string.keepalive_notification_title)
        val text = when {
            names.isEmpty() -> title
            names.size == 1 -> context.getString(R.string.keepalive_notification_single, names.first())
            else -> context.getString(
                R.string.keepalive_notification_multiple,
                names.take(2).joinToString(", "),
                names.size
            )
        }

        val contentIntent = if (sessions.size == 1) {
            PwaShortcutManager.createLaunchIntent(context, sessions.first().pwaId, false)
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_KEEP_ALIVE_CONTENT,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, PwaKeepAliveStopReceiver::class.java).apply {
            action = PwaKeepAliveService.ACTION_STOP_ALL
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_KEEP_ALIVE_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_KEEP_ALIVE)
            .setSmallIcon(R.drawable.ic_stat_keepalive)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, context.getString(R.string.keepalive_notification_stop), stopPendingIntent)

        sessions.firstOrNull()?.iconPath?.let { path ->
            loadBitmap(path)?.let { builder.setLargeIcon(it) }
        }
        return builder.build()
    }

    fun showWebNotification(
        context: Context,
        pwaId: Long,
        pwaName: String,
        iconPath: String?,
        key: String?,
        title: String?,
        body: String?,
        silent: Boolean
    ) {
        if (!canPostNotifications(context)) return
        try {
            ensureChannels(context)
            val safeKey = (key?.takeIf { it.isNotBlank() } ?: "default").take(200)
            val notificationTag = buildWebNotificationTag(pwaId, safeKey)
            val safeTitle = title?.trim().orEmpty().take(200).ifBlank { pwaName }
            val safeBody = body?.trim().orEmpty().take(2000)

            val contentIntent = PwaShortcutManager.createLaunchIntent(context, pwaId, false)
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_WEB_CONTENT,
                contentIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_WEB_NOTIFICATIONS)
                .setSmallIcon(R.drawable.ic_stat_keepalive)
                .setContentTitle(safeTitle)
                .setContentText(safeBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(safeBody))
                .setContentIntent(contentPendingIntent)
                .setAutoCancel(true)
                .setSilent(silent)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis())
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)

            iconPath?.let { path -> loadBitmap(path)?.let { builder.setLargeIcon(it) } }
            NotificationManagerCompat.from(context).notify(notificationTag, WEB_NOTIFICATION_ID, builder.build())
        } catch (_: Exception) {
            // 权限被系统动态撤销或通知服务异常时静默忽略，避免影响网页运行
        }
    }

    fun cancelWebNotification(context: Context, pwaId: Long, key: String?) {
        try {
            val safeKey = (key?.takeIf { it.isNotBlank() } ?: "default").take(200)
            NotificationManagerCompat.from(context)
                .cancel(buildWebNotificationTag(pwaId, safeKey), WEB_NOTIFICATION_ID)
        } catch (_: Exception) {}
    }

    fun cancelKeepAliveNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(KEEP_ALIVE_NOTIFICATION_ID)
        } catch (_: Exception) {}
    }

    private fun buildWebNotificationTag(pwaId: Long, key: String): String = "web_" + pwaId + "_" + key

    private fun loadBitmap(path: String): Bitmap? {
        return try {
            val file = File(path)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        } catch (_: Throwable) {
            null
        }
    }
}
