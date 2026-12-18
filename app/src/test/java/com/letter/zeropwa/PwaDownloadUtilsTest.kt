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
    fun interceptorScriptExposesBridgeHooks() {
        val script = PwaDownloadScript.INTERCEPTOR_JS
        assertTrue(script.contains("__zeroPwaDownloadBridge"))
        assertTrue(script.contains("__zeroPwaHandleDownloadUrl"))
        assertTrue(script.contains("hasAttribute('download')"))
    }
}
