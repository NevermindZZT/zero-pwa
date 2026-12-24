package com.letter.zeropwa.ui.container

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.Locale

/**
 * 下载处理相关的纯逻辑工具：协议识别、MIME 规范化、文件名解析与净化。
 */
object PwaDownloadUtils {

    private const val DEFAULT_MIME = "application/octet-stream"
    private const val MAX_FILE_NAME_LENGTH = 180
    private const val MAX_EXTENSION_LENGTH = 16
    private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val MIME_PATTERN = Regex("^[a-z0-9.+-]+/[a-z0-9.+-]+$")
    private val EXTENDED_FILENAME_STAR_PATTERN = Regex("(?i)(?:^|;)\\s*filename\\*\\s*=\\s*(\"[^\"]*\"|[^;]*)")
    private val FILENAME_QUOTED_PATTERN = Regex("(?i)(?:^|;)\\s*filename\\s*=\\s*\"((?:\\\\.|[^\"])*)\"")
    private val FILENAME_UNQUOTED_PATTERN = Regex("(?i)(?:^|;)\\s*filename\\s*=\\s*([^;]*)")
    private val UUID_LIKE_PATTERN = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", RegexOption.IGNORE_CASE)
    private val DOWNLOAD_TIMESTAMP_PATTERN = Regex("^download-\\d+$", RegexOption.IGNORE_CASE)

    private val GENERIC_BASE_NAMES = setOf(
        "download", "file", "downloadfile", "index", "resource", "content",
        "attachment", "api", "raw", "vscode-remote-resource", "blob", "data"
    )

    private val QUERY_NAME_KEYS = listOf(
        "filename", "file_name", "file-name", "download_name", "downloadname", "name", "file"
    )
    private val QUERY_PATH_KEYS = listOf("path", "filepath", "file_path", "object", "key", "download")
    private val QUERY_BOOLEAN_VALUES = setOf("1", "0", "true", "false", "yes", "no")

    private val MIME_EXTENSIONS = mapOf(
        "application/vnd.android.package-archive" to "apk",
        "application/zip" to "zip",
        "application/x-zip-compressed" to "zip",
        "application/vnd.rar" to "rar",
        "application/x-rar-compressed" to "rar",
        "application/x-7z-compressed" to "7z",
        "application/gzip" to "gz",
        "application/x-gzip" to "gz",
        "application/x-tar" to "tar",
        "application/pdf" to "pdf",
        "application/json" to "json",
        "application/xml" to "xml",
        "text/xml" to "xml",
        "text/plain" to "txt",
        "text/html" to "html",
        "text/css" to "css",
        "text/csv" to "csv",
        "text/javascript" to "js",
        "application/javascript" to "js",
        "application/x-javascript" to "js",
        "application/msword" to "doc",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.ms-powerpoint" to "ppt",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
        "application/epub+zip" to "epub",
        "image/jpeg" to "jpg",
        "image/jpg" to "jpg",
        "image/png" to "png",
        "image/gif" to "gif",
        "image/webp" to "webp",
        "image/bmp" to "bmp",
        "image/svg+xml" to "svg",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "audio/mpeg" to "mp3",
        "audio/mp3" to "mp3",
        "audio/mp4" to "m4a",
        "audio/x-m4a" to "m4a",
        "audio/aac" to "aac",
        "audio/ogg" to "ogg",
        "audio/wav" to "wav",
        "audio/x-wav" to "wav",
        "audio/webm" to "weba",
        "audio/flac" to "flac",
        "audio/amr" to "amr",
        "video/mp4" to "mp4",
        "video/webm" to "webm",
        "video/quicktime" to "mov",
        "video/x-matroska" to "mkv",
        "video/mpeg" to "mpeg",
        "video/3gpp" to "3gp"
    )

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
     * 根据 MIME 推荐扩展名。application/octet-stream 无法说明真实类型，返回 null，
     * 避免把原本正确的本地文件名强行改成 .bin。
     */
    fun extensionForMimeType(mimeType: String?): String? {
        val cleaned = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (!MIME_PATTERN.matches(cleaned) || cleaned == DEFAULT_MIME) return null
        return MIME_EXTENSIONS[cleaned] ?: when {
            cleaned.startsWith("text/") -> "txt"
            else -> null
        }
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
            name = if (dot > 0 && name.length - dot <= MAX_EXTENSION_LENGTH + 1) {
                val base = name.substring(0, dot)
                val ext = name.substring(dot)
                base.take((MAX_FILE_NAME_LENGTH - ext.length).coerceAtLeast(1)) + ext
            } else {
                name.substring(0, MAX_FILE_NAME_LENGTH)
            }
        }
        return name
    }

    /**
     * 解析 Content-Disposition 中的文件名，兼容 RFC 6266/RFC 5987：
     * - filename*=UTF-8''%E6%8A%A5%E5%91%8A.apk
     * - filename="app-release.apk" / filename=app-release.apk
     */
    fun parseContentDispositionFileName(contentDisposition: String?): String? {
        val header = contentDisposition?.trim().orEmpty()
        if (header.isEmpty()) return null

        val extendedValue = EXTENDED_FILENAME_STAR_PATTERN.find(header)
            ?.groupValues?.getOrNull(1)
            ?.trim()
            ?.trim('"')
        if (!extendedValue.isNullOrEmpty()) {
            val decoded = decodeExtendedValue(extendedValue)
            sanitizeOptional(decoded)?.let { return it }
        }

        val quoted = FILENAME_QUOTED_PATTERN.find(header)?.groupValues?.getOrNull(1)
        val plainValue = quoted
            ?.replace("\\\"", "\"")
            ?.replace("\\\\", "\\")
            ?: FILENAME_UNQUOTED_PATTERN.find(header)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
        if (plainValue.isNullOrBlank()) return null

        val decoded = if (plainValue.contains('%')) decodeUrlComponent(plainValue, plusAsSpace = false) else plainValue
        return sanitizeOptional(decoded)
    }

    /**
     * 综合多个来源得到稳定的下载文件名：
     * 1. 页面通过 <a download> 或 Blob 元数据给出的名称；
     * 2. 服务端 Content-Disposition；
     * 3. URL 路径或常见查询参数中的文件名（例如 ?path=/repo/app-release.apk）；
     * 4. MIME 类型补全缺失的扩展名。
     * 已有扩展名不会被 MIME 改写，避免 apk/zip 等被错误替换为 bin。
     */
    fun resolveFileName(
        url: String?,
        contentDisposition: String?,
        mimeType: String?,
        suggestedFileName: String? = null,
        fallback: String = "download"
    ): String {
        val candidates = mutableListOf<String>()
        sanitizeOptional(suggestedFileName)?.let { candidates += it }
        parseContentDispositionFileName(contentDisposition)?.let { candidates += it }
        candidates += extractUrlCandidateNames(url)

        val chosen = candidates.firstOrNull { !isGenericPlaceholder(it) && hasExtension(it) }
            ?: candidates.firstOrNull { !isGenericPlaceholder(it) }
            ?: candidates.firstOrNull()
            ?: fallback
        val baseName = sanitizeFileName(chosen, fallback)
        return applyMimeExtension(baseName, extractDataUrlMimeType(url) ?: mimeType)
    }

    /**
     * 名称不明确（例如只剩 file.bin、download 或纯接口路径）时，允许发起一次轻量
     * 服务端元数据探测，优先从响应头/最终重定向地址恢复真实文件名。
     */
    fun needsRemoteFileNameLookup(
        url: String?,
        contentDisposition: String?,
        mimeType: String?,
        suggestedFileName: String? = null
    ): Boolean {
        val candidates = mutableListOf<String>()
        sanitizeOptional(suggestedFileName)?.let { candidates += it }
        parseContentDispositionFileName(contentDisposition)?.let { candidates += it }
        candidates += extractUrlCandidateNames(url)
        return candidates.none { !isGenericPlaceholder(it) && hasExtension(it) }
    }

    fun ensureExtension(fileName: String, mimeType: String?): String {
        val sanitized = sanitizeFileName(fileName)
        return applyMimeExtension(sanitized, mimeType)
    }

    private fun applyMimeExtension(fileName: String, mimeType: String?): String {
        if (!hasExtension(fileName)) {
            val extension = extensionForMimeType(mimeType) ?: return fileName
            return "$fileName.$extension"
        }
        if (isGenericPlaceholder(fileName) && fileName.endsWith(".bin", ignoreCase = true)) {
            val extension = extensionForMimeType(mimeType) ?: return fileName
            val base = fileName.substringBeforeLast('.')
            return "$base.$extension"
        }
        return fileName
    }

    private fun extractUrlCandidateNames(url: String?): List<String> {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty() || isBlobUrl(trimmed) || isDataUrl(trimmed) || !isHttpUrl(trimmed)) return emptyList()
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return emptyList()
        }

        val result = mutableListOf<String>()
        val rawPath = uri.rawPath.orEmpty()
        if (rawPath.isNotEmpty()) {
            val decodedPath = decodeUrlComponent(rawPath, plusAsSpace = false)
            val segment = decodedPath.substringAfterLast('/').trim()
            sanitizeOptional(segment)?.let { result += it }
        }

        val rawQuery = uri.rawQuery
        if (!rawQuery.isNullOrBlank()) {
            val pairs = rawQuery.split('&').mapNotNull { part ->
                if (part.isEmpty()) return@mapNotNull null
                val idx = part.indexOf('=')
                val key = decodeUrlComponent(if (idx >= 0) part.substring(0, idx) else part, plusAsSpace = true)
                    .lowercase(Locale.ROOT)
                val value = if (idx >= 0) decodeUrlComponent(part.substring(idx + 1), plusAsSpace = true) else ""
                key to value
            }

            pairs.forEach { (key, value) ->
                if (key == "response-content-disposition" || key == "content-disposition") {
                    parseContentDispositionFileName(value)?.let { result += it }
                }
            }
            QUERY_NAME_KEYS.forEach { targetKey ->
                pairs.filter { it.first == targetKey }.forEach { (_, value) ->
                    val candidate = value.substringAfterLast('/').substringAfterLast('\\').trim()
                    if (isUsableQueryName(candidate, requireExtension = false)) {
                        sanitizeOptional(candidate)?.let { result += it }
                    }
                }
            }
            QUERY_PATH_KEYS.forEach { targetKey ->
                pairs.filter { it.first == targetKey }.forEach { (_, value) ->
                    val candidate = value.substringAfterLast('/').substringAfterLast('\\').trim()
                    if (isUsableQueryName(candidate, requireExtension = true)) {
                        sanitizeOptional(candidate)?.let { result += it }
                    }
                }
            }
        }
        return result
    }

    private fun extractDataUrlMimeType(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (!isDataUrl(trimmed)) return null
        val comma = trimmed.indexOf(',')
        val header = trimmed.substring(5, if (comma >= 0) comma else trimmed.length)
        val mime = header.substringBefore(';').trim().lowercase(Locale.ROOT)
        return mime.takeIf { MIME_PATTERN.matches(it) }
    }

    private fun isUsableQueryName(candidate: String, requireExtension: Boolean): Boolean {
        if (candidate.isEmpty()) return false
        if (candidate.lowercase(Locale.ROOT) in QUERY_BOOLEAN_VALUES) return false
        if (requireExtension && !hasExtension(candidate)) return false
        return true
    }

    private fun hasExtension(fileName: String): Boolean {
        val dot = fileName.lastIndexOf('.')
        if (dot <= 0 || dot >= fileName.length - 1) return false
        val extension = fileName.substring(dot + 1)
        return extension.length <= MAX_EXTENSION_LENGTH && extension.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    private fun isGenericPlaceholder(fileName: String): Boolean {
        val lower = fileName.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return true
        val dot = lower.lastIndexOf('.')
        val base = if (dot > 0) lower.substring(0, dot) else lower
        if (base in GENERIC_BASE_NAMES) return true
        if (DOWNLOAD_TIMESTAMP_PATTERN.matches(base)) return true
        return UUID_LIKE_PATTERN.matches(base)
    }

    private fun sanitizeOptional(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val candidate = trimmed.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = candidate.replace(INVALID_FILE_CHARS, "_").trim('.', ' ')
        if (cleaned.isEmpty()) return null
        return sanitizeFileName(cleaned)
    }

    private fun decodeExtendedValue(value: String): String {
        val parts = value.split('\'', limit = 3)
        val charsetName = if (parts.size == 3) parts[0] else ""
        val encoded = if (parts.size == 3) parts[2] else value
        val charset: Charset = try {
            if (charsetName.isBlank()) Charsets.UTF_8 else Charset.forName(charsetName)
        } catch (_: Exception) {
            Charsets.UTF_8
        }
        return try {
            URLDecoder.decode(encoded.replace("+", "%2B"), charset.name())
        } catch (_: Exception) {
            encoded
        }
    }

    private fun decodeUrlComponent(raw: String, plusAsSpace: Boolean): String {
        val normalized = if (plusAsSpace) raw else raw.replace("+", "%2B")
        return try {
            URLDecoder.decode(normalized, "UTF-8")
        } catch (_: Exception) {
            raw
        }
    }
}
