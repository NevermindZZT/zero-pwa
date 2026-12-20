package com.letter.zeropwa.keepalive

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat

/**
 * 仅作为后台保活的进程锚点：持有常驻通知与（应用退到后台时的）Partial WakeLock。
 * 不创建额外 WebView，原有 PWA 容器中的页面继续运行。
 */
class PwaKeepAliveService : Service() {
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        instance = this
        PwaNotificationHelper.ensureChannels(this)
        registerNetworkCallback()
        PwaKeepAliveCoordinator.onServiceCreated()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = PwaNotificationHelper.buildKeepAliveNotification(
            this,
            PwaKeepAliveCoordinator.activeSessionInfos()
        )
        startForegroundCompat(notification)
        PwaKeepAliveCoordinator.onServiceForegroundStarted()
        if (PwaKeepAliveCoordinator.activeSessionInfos().isEmpty()) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    fun refreshNotification() {
        if (!foregroundStarted) return
        val sessions = PwaKeepAliveCoordinator.activeSessionInfos()
        if (sessions.isEmpty()) {
            stopSelf()
            return
        }
        try {
            NotificationManagerCompat.from(this).notify(
                PwaNotificationHelper.KEEP_ALIVE_NOTIFICATION_ID,
                PwaNotificationHelper.buildKeepAliveNotification(this, sessions)
            )
        } catch (_: Exception) {}
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    PwaNotificationHelper.KEEP_ALIVE_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                ServiceCompat.startForeground(
                    this,
                    PwaNotificationHelper.KEEP_ALIVE_NOTIFICATION_ID,
                    notification,
                    0
                )
            }
            foregroundStarted = true
        } catch (e: Exception) {
            Log.w("PwaKeepAlive", "startForeground failed", e)
            stopSelf()
        }
    }

    private fun registerNetworkCallback() {
        try {
            val manager = getSystemService(ConnectivityManager::class.java) ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    PwaKeepAliveCoordinator.onNetworkAvailable()
                }
            }
            manager.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        } catch (e: Exception) {
            Log.w("PwaKeepAlive", "registerDefaultNetworkCallback failed", e)
        }
    }

    override fun onDestroy() {
        networkCallback?.let { callback ->
            try {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {}
        }
        networkCallback = null
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        PwaNotificationHelper.cancelKeepAliveNotification(this)
        if (instance === this) instance = null
        foregroundStarted = false
        PwaKeepAliveCoordinator.onServiceDestroyed()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var instance: PwaKeepAliveService? = null
            private set

        const val ACTION_STOP_ALL = "com.letter.zeropwa.action.STOP_KEEP_ALIVE"
    }
}
