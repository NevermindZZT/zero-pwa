package com.letter.zeropwa

import com.letter.zeropwa.ui.container.PwaDownloadScript
import com.letter.zeropwa.ui.container.PwaDownloadUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PwaDownloadUtilsTest {

    @Test
    fun detectsDownloadUrlSchemes() {
        assertTrue(PwaDownloadUtils.isBlobUrl("blob:https://example.com/abc"))
        assertTrue(PwaDownloadUtils.isDataUrl("data:text/plain;base64,SGVsbG8="))
        assertTrue(PwaDownloadUtils.isHttpUrl("https://example.com/file.pdf"))
        assertTrue(PwaDownloadUtils.isHttpUrl(" http://example.com/file "))

        assertFalse(PwaDownloadUtils.isHttpUrl("blob:https://example.com/abc"))
        assertFalse(PwaDownloadUtils.isHttpUrl("data:text/plain;base64,SGVsbG8="))
        assertFalse(PwaDownloadUtils.isBlobUrl("https://example.com/file.pdf"))
    }

    @Test
    fun webViewHandledSchemesAreNotSentToExternalApps() {
        // blob:/data: 必须交给 WebView / 注入脚本处理，不能被外部 Intent 拦截
        assertTrue(PwaDownloadUtils.isWebViewInternalScheme("blob"))
        assertTrue(PwaDownloadUtils.isWebViewInternalScheme("data"))
        assertTrue(PwaDownloadUtils.isWebViewInternalScheme("https"))
        assertTrue(PwaDownloadUtils.isWebViewInternalScheme("BLOB"))

        assertFalse(PwaDownloadUtils.isWebViewInternalScheme("mailto"))
        assertFalse(PwaDownloadUtils.isWebViewInternalScheme("tel"))
        assertFalse(PwaDownloadUtils.isWebViewInternalScheme("intent"))
    }

    @Test
    fun sanitizesFileNames() {
        assertEquals("report.pdf", PwaDownloadUtils.sanitizeFileName("report.pdf"))
        assertEquals("evil_script.sh", PwaDownloadUtils.sanitizeFileName("C:\\temp/evil:script.sh"))
        assertEquals("a_b_c_.txt", PwaDownloadUtils.sanitizeFileName("a:b*c?.txt"))
        assertEquals("download", PwaDownloadUtils.sanitizeFileName(""))
        assertEquals("download", PwaDownloadUtils.sanitizeFileName("   ...   "))
    }

    @Test
    fun truncatesLongFileNamesKeepingExtension() {
        val longName = "a".repeat(300) + ".pdf"
        val sanitized = PwaDownloadUtils.sanitizeFileName(longName)
        assertEquals(180, sanitized.length)
        assertTrue(sanitized.endsWith(".pdf"))
    }

    @Test
    fun normalizesMimeType() {
        assertEquals("application/pdf", PwaDownloadUtils.normalizeMimeType("Application/PDF; charset=utf-8"))
        assertEquals("application/octet-stream", PwaDownloadUtils.normalizeMimeType(""))
        assertEquals("application/octet-stream", PwaDownloadUtils.normalizeMimeType("not a mime"))
    }

    @Test
    fun extractHostForConfirmationDialog() {
        assertEquals("example.com", PwaDownloadUtils.extractHost("https://example.com/a/b.pdf"))
        assertEquals("sub.example.com", PwaDownloadUtils.extractHost(" http://sub.example.com:8080/x "))
        assertEquals("", PwaDownloadUtils.extractHost(""))
        assertEquals("", PwaDownloadUtils.extractHost(null))
    }

    @Test
    fun interceptorScriptExposesBridgeHooks() {
        val script = PwaDownloadScript.INTERCEPTOR_JS
        assertTrue(script.contains("__zeroPwaDownloadBridge"))
        assertTrue(script.contains("__zeroPwaHandleDownloadUrl"))
        assertTrue(script.contains("hasAttribute('download')"))
        assertTrue(script.contains("createObjectURL"))
        assertTrue(script.contains("composedPath"))
        // 下载前二次确认：脚本需先请求原生确认，再在用户同意后开始传输
        assertTrue(script.contains("requestBlobDownload"))
        assertTrue(script.contains("__zeroPwaStartPendingTransfer"))
        assertTrue(script.contains("__zeroPwaCancelPendingTransfer"))
    }

    @Test
    fun parsesContentDispositionFilenames() {
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.parseContentDispositionFileName("attachment; filename=app-release.apk")
        )
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.parseContentDispositionFileName("attachment; filename=\"app-release.apk\"")
        )
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.parseContentDispositionFileName("attachment; filename*=UTF-8''app-release%2Eapk")
        )
        assertEquals(
            "\u62a5\u544a.pdf",
            PwaDownloadUtils.parseContentDispositionFileName("attachment; filename*=UTF-8''%E6%8A%A5%E5%91%8A.pdf")
        )
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.parseContentDispositionFileName(
                "attachment; filename=\"old.bin\"; filename*=UTF-8''app-release.apk"
            )
        )
        assertEquals(null, PwaDownloadUtils.parseContentDispositionFileName("attachment"))
    }

    @Test
    fun preservesExtensionWhenMimeIsGeneric() {
        // Android URLUtil 会在 MIME 与应用类型不一致时把 .apk 改成 .bin，这里必须保留原后缀
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.resolveFileName(
                url = "https://example.com/builds/app-release.apk",
                contentDisposition = null,
                mimeType = "application/octet-stream"
            )
        )
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.resolveFileName(
                url = "https://example.com/builds/app-release.apk",
                contentDisposition = "attachment; filename=\"app-release.apk\"",
                mimeType = "application/octet-stream"
            )
        )
    }

    @Test
    fun extractsFilenameFromQueryPath() {
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.resolveFileName(
                url = "https://remote-access.example/vscode-remote-resource?path=%2Fhome%2Fzander%2Fapp-release.apk&download=1",
                contentDisposition = null,
                mimeType = "application/octet-stream"
            )
        )
        assertEquals(
            "report.pdf",
            PwaDownloadUtils.resolveFileName(
                url = "https://example.com/download?filename=report.pdf&token=abc",
                contentDisposition = null,
                mimeType = null
            )
        )
    }

    @Test
    fun prefersMeaningfulNameOverGenericPlaceholder() {
        assertEquals(
            "app-release.apk",
            PwaDownloadUtils.resolveFileName(
                url = "https://example.com/files/app-release.apk",
                contentDisposition = "attachment; filename=\"file.bin\"",
                mimeType = "application/vnd.android.package-archive",
                suggestedFileName = "file.bin"
            )
        )
    }

    @Test
    fun appendsExtensionFromMimeWithoutReplacingExistingOne() {
        assertEquals(
            "recording.mp3",
            PwaDownloadUtils.resolveFileName(
                url = "https://example.com/download?id=1",
                contentDisposition = null,
                mimeType = "audio/mpeg",
                suggestedFileName = "recording"
            )
        )
        assertEquals(
            "recording.mp3",
            PwaDownloadUtils.resolveFileName(
                url = null,
                contentDisposition = null,
                mimeType = "audio/mpeg",
                suggestedFileName = "recording.mp3"
            )
        )
        assertEquals(
            "download",
            PwaDownloadUtils.resolveFileName(
                url = "https://example.com/",
                contentDisposition = null,
                mimeType = "application/octet-stream"
            )
        )
    }

    @Test
    fun blobAndDataUrlsDoNotUseMeaninglessObjectIds() {
        assertEquals(
            "download.apk",
            PwaDownloadUtils.resolveFileName(
                url = "blob:https://example.com/8b6e8f1c-9f31-4d33-a4c2-520a1cf08478",
                contentDisposition = null,
                mimeType = "application/vnd.android.package-archive"
            )
        )
        assertEquals(
            "download.pdf",
            PwaDownloadUtils.resolveFileName(
                url = "data:application/pdf;base64,JVBERi0xLjQK",
                contentDisposition = null,
                mimeType = null
            )
        )
    }

    @Test
    fun detectsWhenRemoteLookupIsNeeded() {
        assertTrue(
            PwaDownloadUtils.needsRemoteFileNameLookup(
                url = "https://example.com/download",
                contentDisposition = null,
                mimeType = "application/octet-stream"
            )
        )
        assertFalse(
            PwaDownloadUtils.needsRemoteFileNameLookup(
                url = "https://example.com/files/app-release.apk",
                contentDisposition = null,
                mimeType = "application/octet-stream"
            )
        )
        assertFalse(
            PwaDownloadUtils.needsRemoteFileNameLookup(
                url = "https://example.com/download?id=1",
                contentDisposition = "attachment; filename*=UTF-8''app-release.apk",
                mimeType = "application/octet-stream"
            )
        )
    }
}
