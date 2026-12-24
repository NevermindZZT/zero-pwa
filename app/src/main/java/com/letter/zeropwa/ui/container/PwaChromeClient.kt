package com.letter.zeropwa.ui.container

import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView

class PwaChromeClient(
    private val onProgressChangedListener: (Int) -> Unit,
    private val onTitleReceivedListener: (String) -> Unit,
    private val onFileChooserListener: (ValueCallback<Array<Uri>>?, FileChooserParams?) -> Boolean,
    private val onPermissionRequestListener: (PermissionRequest) -> Unit,
    private val onGeolocationPermissionListener: (String, GeolocationPermissions.Callback) -> Unit
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        onProgressChangedListener(newProgress)
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        if (!title.isNullOrBlank()) {
            onTitleReceivedListener(title)
        }
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        return onFileChooserListener(filePathCallback, fileChooserParams)
    }

    override fun onGeolocationPermissionsShowPrompt(
        origin: String?,
        callback: GeolocationPermissions.Callback?
    ) {
        if (callback == null) return
        // 交由 Activity 检查/申请 Android 定位运行时权限后再回调，避免未授权时静默失败
        onGeolocationPermissionListener(origin.orEmpty(), callback)
    }

    override fun onPermissionRequest(request: PermissionRequest?) {
        if (request == null) return
        // 支持 WebRTC 摄像头与麦克风等网页授权请求，由 Activity 先申请对应的 Android 运行时权限
        onPermissionRequestListener(request)
    }
}
