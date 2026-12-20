package com.letter.zeropwa.keepalive

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface

/**
 * 暴露给网页的 Notification API 原生桥接。
 * 所有 WebView 回调都转发到主线程，避免在 JavaBridge 线程操作通知/Activity。
 */
class PwaNotificationJsBridge(
    context: Context,
    private val pwaId: Long,
    private val pwaName: String,
    private val iconPath: String?,
    private val onPermissionRequest: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun getPermission(): String = PwaNotificationHelper.getWebNotificationPermission(appContext)

    @JavascriptInterface
    fun requestPermission(requestId: String?) {
        val id = requestId?.take(120) ?: return
        mainHandler.post { onPermissionRequest(id) }
    }

    @JavascriptInterface
    fun show(key: String?, title: String?, body: String?, silent: Boolean) {
        mainHandler.post {
            PwaNotificationHelper.showWebNotification(
                context = appContext,
                pwaId = pwaId,
                pwaName = pwaName,
                iconPath = iconPath,
                key = key,
                title = title,
                body = body,
                silent = silent
            )
        }
    }

    @JavascriptInterface
    fun close(key: String?) {
        mainHandler.post {
            PwaNotificationHelper.cancelWebNotification(appContext, pwaId, key)
        }
    }
}
