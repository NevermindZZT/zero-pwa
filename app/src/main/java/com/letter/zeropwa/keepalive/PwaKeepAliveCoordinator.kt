package com.letter.zeropwa.keepalive

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.webkit.WebView
import androidx.core.content.ContextCompat
import com.letter.zeropwa.data.db.PwaRepository
import com.letter.zeropwa.data.model.PwaItem
import java.lang.ref.WeakReference
import java.util.UUID

/**
 * 进程内保活会话协调器。
 * 仅负责维护仍在运行中的 PWA 容器会话，并由前台服务承接进程生命周期。
 */
object PwaKeepAliveCoordinator {
    private const val TAG = "PwaKeepAlive"
    private const val WAKE_LOCK_TAG = "ZeroPwa:KeepAlive"

    private data class Session(
        val token: String,
        val pwaId: Long,
        var appName: String,
        var iconPath: String?,
        val webViewRef: WeakReference<WebView>
    )

    private lateinit var appContext: Context
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessions = LinkedHashMap<String, Session>()
    private var startedActivityCount = 0
    private var appInForeground = true
    private var wakeLock: PowerManager.WakeLock? = null

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        PwaNotificationHelper.ensureChannels(appContext)
        val app = appContext as? Application ?: return
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
                if (startedActivityCount == 1) {
                    appInForeground = true
                    releaseWakeLock()
                    ensureServiceRunning()
                }
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (startedActivityCount == 0) {
                    appInForeground = false
                    acquireWakeLockIfNeeded()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    fun register(context: Context, pwa: PwaItem, webView: WebView): String? {
        if (!pwa.enableBackgroundKeepAlive) return null
        if (!::appContext.isInitialized) init(context)
        cleanupDeadSessions()
        val token = "keepalive-" + pwa.id + "-" + UUID.randomUUID()
        sessions[token] = Session(
            token = token,
            pwaId = pwa.id,
            appName = pwa.displayName,
            iconPath = pwa.iconPath,
            webViewRef = WeakReference(webView)
        )
        ensureServiceRunning()
        PwaKeepAliveService.instance?.refreshNotification()
        acquireWakeLockIfNeeded()
        return token
    }

    fun update(token: String, pwa: PwaItem) {
        val session = sessions[token] ?: return
        session.appName = pwa.displayName
        session.iconPath = pwa.iconPath
        PwaKeepAliveService.instance?.refreshNotification()
    }

    fun unregister(token: String?) {
        if (token.isNullOrBlank()) return
        if (sessions.remove(token) == null) return
        cleanupDeadSessions()
        if (sessions.isEmpty()) {
            releaseWakeLock()
            stopService()
        } else {
            PwaKeepAliveService.instance?.refreshNotification()
            acquireWakeLockIfNeeded()
        }
    }

    /**
     * 关闭某个 PWA 的全部保活会话（用于应用内关闭开关或删除 PWA，即使该 PWA 容器当前在后台）。
     */
    fun stopSessionsForPwa(pwaId: Long) {
        val tokens = sessions.values.filter { it.pwaId == pwaId }.map { it.token }
        if (tokens.isEmpty()) return
        tokens.forEach { sessions.remove(it) }
        cleanupDeadSessions()
        if (sessions.isEmpty()) {
            releaseWakeLock()
            stopService()
        } else {
            PwaKeepAliveService.instance?.refreshNotification()
            acquireWakeLockIfNeeded()
        }
    }

    fun isRegistered(token: String?): Boolean {
        return !token.isNullOrBlank() && sessions.containsKey(token)
    }

    fun activeSessionInfos(): List<KeepAliveSessionInfo> {
        cleanupDeadSessions()
        return sessions.values.map {
            KeepAliveSessionInfo(pwaId = it.pwaId, appName = it.appName, iconPath = it.iconPath)
        }
    }

    internal fun onServiceCreated() {
        acquireWakeLockIfNeeded()
    }

    internal fun onServiceForegroundStarted() {
        acquireWakeLockIfNeeded()
    }

    internal fun onServiceDestroyed() {
        releaseWakeLock()
        if (::appContext.isInitialized) {
            PwaNotificationHelper.cancelKeepAliveNotification(appContext)
        }
    }

    internal fun onNetworkAvailable() {
        mainHandler.postDelayed({
            cleanupDeadSessions()
            sessions.values.forEach { session ->
                try {
                    session.webViewRef.get()?.evaluateJavascript(PwaBackgroundScripts.RECONNECT_PULSE_JS, null)
                } catch (_: Exception) {}
            }
        }, 500L)
    }

    /**
     * 通知栏“停止”操作：停止所有后台保活并关闭对应 PWA 的开关。
     */
    fun stopAllAndDisable(context: Context) {
        val pwaIds = sessions.values.map { it.pwaId }.distinct()
        sessions.clear()
        releaseWakeLock()
        if (pwaIds.isNotEmpty()) {
            PwaRepository.getInstance(context.applicationContext).disableBackgroundKeepAlive(pwaIds)
        }
        if (::appContext.isInitialized) {
            stopService()
        }
    }

    private fun ensureServiceRunning() {
        if (!::appContext.isInitialized) return
        cleanupDeadSessions()
        if (sessions.isEmpty()) return
        if (PwaKeepAliveService.instance != null) return
        try {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, PwaKeepAliveService::class.java)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start keep-alive foreground service", e)
        }
    }

    private fun stopService() {
        if (!::appContext.isInitialized) return
        try {
            appContext.stopService(Intent(appContext, PwaKeepAliveService::class.java))
        } catch (_: Exception) {}
        PwaNotificationHelper.cancelKeepAliveNotification(appContext)
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLockIfNeeded() {
        if (!::appContext.isInitialized) return
        if (sessions.isEmpty() || appInForeground) return
        if (PwaKeepAliveService.instance == null) return
        try {
            val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val lock = wakeLock ?: powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                WAKE_LOCK_TAG
            ).apply {
                setReferenceCounted(false)
            }.also { wakeLock = it }
            if (!lock.isHeld) lock.acquire()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire partial wake lock", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { lock ->
                if (lock.isHeld) lock.release()
            }
        } catch (_: Exception) {}
    }

    private fun cleanupDeadSessions() {
        val iterator = sessions.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value.webViewRef.get() == null) {
                iterator.remove()
            }
        }
    }
}
