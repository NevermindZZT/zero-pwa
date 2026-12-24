package com.letter.zeropwa.ui.container

import android.Manifest

/**
 * 将 WebView 的媒体权限请求映射为 Android 运行时权限。
 * 独立成纯逻辑对象，便于在本地单元测试中覆盖映射与组合判断。
 */
internal object WebPermissionPolicy {
    // 与 android.webkit.PermissionRequest.RESOURCE_* 常量保持一致的字符串值。
    const val RESOURCE_AUDIO_CAPTURE = "android.webkit.resource.AUDIO_CAPTURE"
    const val RESOURCE_VIDEO_CAPTURE = "android.webkit.resource.VIDEO_CAPTURE"

    fun requiredCapturePermissions(resources: List<String>): List<String> {
        val permissions = LinkedHashSet<String>()
        if (resources.contains(RESOURCE_AUDIO_CAPTURE)) {
            permissions += Manifest.permission.RECORD_AUDIO
        }
        if (resources.contains(RESOURCE_VIDEO_CAPTURE)) {
            permissions += Manifest.permission.CAMERA
        }
        return permissions.toList()
    }

    fun hasCapturePermissions(resources: List<String>, isGranted: (String) -> Boolean): Boolean {
        return requiredCapturePermissions(resources).all(isGranted)
    }

    fun isLocationPermissionGranted(fineLocationGranted: Boolean, coarseLocationGranted: Boolean): Boolean {
        return fineLocationGranted || coarseLocationGranted
    }
}
