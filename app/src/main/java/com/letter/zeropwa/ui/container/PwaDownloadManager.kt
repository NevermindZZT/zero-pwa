package com.letter.zeropwa.ui.container

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.letter.zeropwa.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * 统一的下载管理器：
 * 1. http(s) 链接通过系统 DownloadManager 下载，并自动附带 WebView 的 Cookie、UA 与 Referer；
 * 2. blob:/data: 链接由页面脚本分片回传后写入应用缓存，完成后发布到系统 Downloads 目录 (MediaStore)。
 */
class PwaDownloadManager private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val sessions = ConcurrentHashMap<String, BlobSession>()

    private class BlobSession(
        val token: String,
        val file: File,
        val fileName: String,
        val mimeType: String,
        val sourceUrl: String?
    ) {
        var output: FileOutputStream? = null
        var closed: Boolean = false
    }

    private fun tempDir(): File = File(appContext.cacheDir, "pwa_downloads").apply { mkdirs() }

    private fun cleanupExpiredTempFiles() {
        try {
            val expireBefore = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            tempDir().listFiles()?.forEach { file ->
                if (file.lastModified() < expireBefore) {
                    file.delete()
                }
            }
        } catch (_: Exception) {}
    }

    private fun toast(message: String) {
        mainHandler.post {
            try {
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {}
        }
    }

    // region http(s) / DownloadManager

    /**
     * 将 http(s) 下载请求提交给系统 DownloadManager。
     * 可安全地从任意线程调用，实际入队操作在主线程执行并自动补齐 Cookie / UA / Referer。
     */
    fun enqueueHttpDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        suggestedFileName: String? = null,
        referer: String? = null
    ): Boolean {
        val trimmedUrl = url.trim()
        if (!PwaDownloadUtils.isHttpUrl(trimmedUrl)) return false
        mainHandler.post {
            try {
                val rawName = when {
                    !suggestedFileName.isNullOrBlank() -> suggestedFileName
                    else -> URLUtil.guessFileName(trimmedUrl, contentDisposition, mimeType)
                }
                val fileName = ensureExtension(PwaDownloadUtils.sanitizeFileName(rawName), mimeType)

                val request = DownloadManager.Request(Uri.parse(trimmedUrl)).apply {
                    val normalizedMime = mimeType?.trim().orEmpty()
                    if (normalizedMime.isNotEmpty()) {
                        setMimeType(normalizedMime)
                    }
                    if (!userAgent.isNullOrBlank()) {
                        addRequestHeader("User-Agent", userAgent)
                    }
                    if (!referer.isNullOrBlank()) {
                        addRequestHeader("Referer", referer)
                    }
                    val cookie = try {
                        CookieManager.getInstance().getCookie(trimmedUrl)
                    } catch (_: Exception) {
                        null
                    }
                    if (!cookie.isNullOrBlank()) {
                        addRequestHeader("Cookie", cookie)
                    }
                    setDescription(appContext.getString(R.string.container_downloading))
                    setTitle(fileName)
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    setAllowedOverMetered(true)
                    setAllowedOverRoaming(true)
                }
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                toast(appContext.getString(R.string.container_download_started, fileName))
            } catch (e: Exception) {
                toast(appContext.getString(R.string.container_download_failed, e.message.orEmpty()))
            }
        }
        return true
    }

    // endregion

    // region blob / data bridge

    fun beginBlobDownload(fileName: String?, mimeType: String?, sourceUrl: String?): String {
        return try {
            val safeName = PwaDownloadUtils.sanitizeFileName(fileName?.takeIf { it.isNotBlank() })
            val mime = PwaDownloadUtils.normalizeMimeType(mimeType)
            val token = UUID.randomUUID().toString()
            val file = File(tempDir(), "$token.tmp")
            val output = FileOutputStream(file)
            sessions[token] = BlobSession(token, file, ensureExtension(safeName, mime), mime, sourceUrl).apply {
                this.output = output
            }
            cleanupExpiredTempFiles()
            token
        } catch (_: Exception) {
            ""
        }
    }

    fun appendBlobChunk(token: String?, base64Chunk: String?): Boolean {
        if (token.isNullOrBlank() || base64Chunk.isNullOrEmpty()) return false
        val session = sessions[token] ?: return false
        return try {
            val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
            synchronized(session) {
                if (session.closed) return false
                session.output?.write(bytes)
                session.output?.flush()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun finishBlobDownload(token: String?) {
        if (token.isNullOrBlank()) return
        val session = sessions.remove(token) ?: return
        try {
            synchronized(session) {
                session.closed = true
                try {
                    session.output?.close()
                } catch (_: Exception) {}
                session.output = null
            }
            ioExecutor.execute { publishBlobSession(session) }
        } catch (e: Exception) {
            session.file.delete()
            toast(appContext.getString(R.string.container_download_failed, e.message.orEmpty()))
        }
    }

    fun cancelBlobDownload(token: String?) {
        if (token.isNullOrBlank()) return
        val session = sessions.remove(token) ?: return
        try {
            synchronized(session) {
                session.closed = true
                try {
                    session.output?.close()
                } catch (_: Exception) {}
                session.output = null
            }
        } catch (_: Exception) {}
        try {
            session.file.delete()
        } catch (_: Exception) {}
    }

    private fun publishBlobSession(session: BlobSession) {
        try {
            if (!session.file.exists() || session.file.length() == 0L) {
                throw IOException("empty file")
            }
            val savedName = session.fileName
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = appContext.contentResolver
                val values = ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, savedName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, session.mimeType)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val collection = android.provider.MediaStore.Downloads.getContentUri(
                    android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
                )
                val item = resolver.insert(collection, values)
                    ?: throw IOException("insert failed")
                try {
                    val out = resolver.openOutputStream(item) ?: throw IOException("open failed")
                    FileInputStream(session.file).use { input ->
                        out.use { output -> input.copyTo(output) }
                    }
                    val finishValues = ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(item, finishValues, null, null)
                } catch (e: Exception) {
                    try {
                        resolver.delete(item, null, null)
                    } catch (_: Exception) {}
                    throw e
                }
                toast(appContext.getString(R.string.container_download_saved, savedName))
            } else {
                val hasPermission = ContextCompat.checkSelfPermission(
                    appContext,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
                val destinationDir = if (hasPermission) {
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                } else {
                    appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
                }
                destinationDir.mkdirs()
                val destination = uniqueFile(destinationDir, savedName)
                FileInputStream(session.file).use { input ->
                    FileOutputStream(destination).use { output -> input.copyTo(output) }
                }
                MediaScannerConnection.scanFile(
                    appContext,
                    arrayOf(destination.absolutePath),
                    arrayOf(session.mimeType),
                    null
                )
                val message = if (hasPermission) {
                    appContext.getString(R.string.container_download_saved, destination.name)
                } else {
                    appContext.getString(R.string.container_download_saved_app, destination.absolutePath)
                }
                toast(message)
            }
        } catch (e: Exception) {
            toast(appContext.getString(R.string.container_download_failed, e.message.orEmpty()))
        } finally {
            try {
                session.file.delete()
            } catch (_: Exception) {}
        }
    }

    // endregion

    private fun ensureExtension(fileName: String, mimeType: String?): String {
        if (fileName.contains('.')) return fileName
        val ext = try {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(PwaDownloadUtils.normalizeMimeType(mimeType))
        } catch (_: Exception) {
            null
        }
        return if (!ext.isNullOrBlank()) "$fileName.$ext" else fileName
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    companion object {
        @Volatile
        private var instance: PwaDownloadManager? = null

        fun getInstance(context: Context): PwaDownloadManager {
            return instance ?: synchronized(this) {
                instance ?: PwaDownloadManager(context).also { instance = it }
            }
        }
    }
}

/**
 * 暴露给注入脚本的下载桥接接口。
 */
class PwaDownloadJsBridge(
    private val manager: PwaDownloadManager,
    private val enqueueHttpUrl: (
        url: String,
        fileName: String,
        mimeType: String,
        referer: String,
        userAgent: String
    ) -> Boolean = { url, fileName, mimeType, referer, userAgent ->
        manager.enqueueHttpDownload(
            url = url,
            userAgent = userAgent,
            contentDisposition = null,
            mimeType = mimeType,
            suggestedFileName = fileName,
            referer = referer
        )
    },
    private val requestBlobDownload: (
        transferId: String,
        fileName: String,
        mimeType: String,
        referer: String
    ) -> Boolean = { _, _, _, _ -> false }
) {

    @android.webkit.JavascriptInterface
    fun begin(fileName: String?, mimeType: String?, sourceUrl: String?): String =
        manager.beginBlobDownload(fileName, mimeType, sourceUrl)

    @android.webkit.JavascriptInterface
    fun appendChunk(token: String?, base64Chunk: String?): Boolean =
        manager.appendBlobChunk(token, base64Chunk)

    @android.webkit.JavascriptInterface
    fun finish(token: String?) {
        manager.finishBlobDownload(token)
    }

    @android.webkit.JavascriptInterface
    fun fail(token: String?) {
        manager.cancelBlobDownload(token)
    }

    @android.webkit.JavascriptInterface
    fun enqueueUrl(
        url: String?,
        fileName: String?,
        mimeType: String?,
        referer: String?,
        userAgent: String?
    ): Boolean = enqueueHttpUrl(
        url.orEmpty(),
        fileName.orEmpty(),
        mimeType.orEmpty(),
        referer.orEmpty(),
        userAgent.orEmpty()
    )

    /**
     * 页面请求下载 blob:/data: 文件时先触发二次确认；
     * 用户确认后原生再回调页面脚本开始分片传输。
     */
    @android.webkit.JavascriptInterface
    fun requestBlobDownload(
        transferId: String?,
        fileName: String?,
        mimeType: String?,
        referer: String?
    ): Boolean = requestBlobDownload(
        transferId.orEmpty(),
        fileName.orEmpty(),
        mimeType.orEmpty(),
        referer.orEmpty()
    )
}
