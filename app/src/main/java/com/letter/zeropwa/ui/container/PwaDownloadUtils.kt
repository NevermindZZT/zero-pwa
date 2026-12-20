package com.letter.zeropwa.ui.container

import java.util.Locale

/**
 * 下载处理相关的纯逻辑工具：协议识别、MIME 规范化与文件名净化。
 */
object PwaDownloadUtils {

    private const val DEFAULT_MIME = "application/octet-stream"
    private const val MAX_FILE_NAME_LENGTH = 180
    private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val MIME_PATTERN = Regex("^[a-z0-9.+-]+/[a-z0-9.+-]+$")

    fun isBlobUrl(url: String?): Boolean =
        url?.trim()?.startsWith("blob:", ignoreCase = true) == true

    fun isDataUrl(url: String?): Boolean =
        url?.trim()?.startsWith("data:", ignoreCase = true) == true

    fun isHttpUrl(url: String?): Boolean {
        val trimmed = url?.trim()?.lowercase(Locale.ROOT) ?: return false
        return trimmed.startsWith("http://") || trimmed.startsWith("https://")
    }

    /**
     * WebView 自身可以处理的协议。这些协议绝不能被 shouldOverrideUrlLoading
     * 当作外部应用链接交给 Intent 拦截，否则 blob:/data: 下载会被直接吞掉。
     */
    fun isWebViewInternalScheme(scheme: String?): Boolean = when (scheme?.lowercase(Locale.ROOT)) {
        "http", "https", "blob", "data", "about", "javascript", "content", "file" -> true
        else -> false
    }

    fun normalizeMimeType(mimeType: String?): String {
        val cleaned = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (MIME_PATTERN.matches(cleaned)) cleaned else DEFAULT_MIME
    }

    /**
     * 提取用于下载确认弹窗展示的来源主机名。
     */
    fun extractHost(url: String?): String {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return try {
            val uri = java.net.URI(trimmed)
            uri.host?.takeIf { it.isNotBlank() } ?: uri.scheme.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun sanitizeFileName(rawName: String?, fallback: String = "download"): String {
        val candidate = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()
        var name = candidate.replace(INVALID_FILE_CHARS, "_").trim('.', ' ')
        if (name.isEmpty()) {
            name = fallback.replace(INVALID_FILE_CHARS, "_").trim('.', ' ').ifEmpty { "download" }
        }
        if (name.length > MAX_FILE_NAME_LENGTH) {
            val dot = name.lastIndexOf('.')
            name = if (dot > 0 && name.length - dot <= 16) {
                val base = name.substring(0, dot)
                val ext = name.substring(dot)
                base.take((MAX_FILE_NAME_LENGTH - ext.length).coerceAtLeast(1)) + ext
            } else {
                name.substring(0, MAX_FILE_NAME_LENGTH)
            }
        }
        return name
    }
}
