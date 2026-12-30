package com.letter.zeropwa.ui.container

import android.annotation.SuppressLint
import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.graphics.ColorUtils
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.letter.zeropwa.R
import com.letter.zeropwa.data.db.PwaRepository
import com.letter.zeropwa.data.model.PwaItem
import com.letter.zeropwa.data.parser.PwaManifestParser
import com.letter.zeropwa.keepalive.PwaBackgroundScripts
import com.letter.zeropwa.keepalive.PwaKeepAliveCoordinator
import com.letter.zeropwa.keepalive.PwaNotificationHelper
import com.letter.zeropwa.keepalive.PwaNotificationJsBridge
import com.letter.zeropwa.shortcut.PwaShortcutManager
import com.letter.zeropwa.ui.theme.ZeroPwaTheme
import com.letter.zeropwa.ui.components.ExpressiveIconBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private data class PendingDownloadRequest(
    val fileName: String,
    val mimeType: String,
    val sourceHost: String,
    val isBlobOrData: Boolean,
    val onConfirm: () -> Unit,
    val onCancel: (() -> Unit)? = null
)

private data class PendingWebMediaPermissionRequest(
    val request: PermissionRequest,
    val resources: Array<String>,
    val requiredPermissions: List<String>
)

private data class PendingWebLocationPermissionRequest(
    val origin: String,
    val callback: GeolocationPermissions.Callback
)

private data class RemoteDownloadMetadata(
    val finalUrl: String?,
    val contentDisposition: String?,
    val contentType: String?,
    val statusCode: Int
)

class PwaContainerActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        com.letter.zeropwa.data.AppLanguage.initialize(newBase)
        super.attachBaseContext(newBase)
    }

    private val languageReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == com.letter.zeropwa.data.AppLanguage.ACTION_CHANGED) {
                recreate()
            }
        }
    }

    private var webView: WebView? = null
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var lastBackPressTime = 0L
    private var pendingDownloadAction: (() -> Unit)? = null
    private val downloadManager by lazy { PwaDownloadManager.getInstance(applicationContext) }
    private val downloadProbeClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
    private var keepAliveSessionToken: String? = null
    private var keepAlivePwa: PwaItem? = null
    private val pendingWebNotificationPermissionRequests = mutableListOf<String>()
    private val pendingWebMediaPermissionRequests = ArrayDeque<PendingWebMediaPermissionRequest>()
    private var activeWebMediaPermissionRequest: PendingWebMediaPermissionRequest? = null
    private val pendingWebLocationPermissionRequests = ArrayDeque<PendingWebLocationPermissionRequest>()
    private var activeWebLocationPermissionRequest: PendingWebLocationPermissionRequest? = null

    private var pendingDownloadRequest by mutableStateOf<PendingDownloadRequest?>(null)
    private val pendingDownloadQueue = ArrayDeque<PendingDownloadRequest>()

    companion object {
        private const val REQUEST_CODE_WRITE_STORAGE = 1001
        private const val REQUEST_CODE_NOTIFICATIONS = 1002
        private const val REQUEST_CODE_WEB_MEDIA = 1003
        private const val REQUEST_CODE_WEB_LOCATION = 1004
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (fileUploadCallback == null) return@registerForActivityResult
        val clipData = result.data?.clipData
        val dataString = result.data?.dataString
        val results: Array<Uri>? = when {
            clipData != null -> {
                Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
            }
            dataString != null -> {
                arrayOf(Uri.parse(dataString))
            }
            else -> null
        }
        fileUploadCallback?.onReceiveValue(results)
        fileUploadCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val filter = android.content.IntentFilter(com.letter.zeropwa.data.AppLanguage.ACTION_CHANGED)
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            languageReceiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val pwaId = extractPwaId(intent)
        if (pwaId <= 0) {
            Toast.makeText(this, "无效的 PWA 标识", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // 统一注册系统返回手势调度器
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleAppBackPressed()
            }
        })

        // Configure before composition: Compose 1.6 consumes all native insets as soon
        // as imePadding reads them, otherwise starving the embedded WebView of safe-area.
        val composeView = createPwaComposeView(this)
        setContentView(composeView)
        composeView.setContent {
            ZeroPwaTheme {
                PwaContainerScreen(
                    pwaId = pwaId,
                    onSetupWebView = { wv -> this.webView = wv },
                    onOpenFileChooser = { callback, params ->
                        fileUploadCallback?.onReceiveValue(null)
                        fileUploadCallback = callback
                        val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "*/*"
                        }
                        try {
                            fileChooserLauncher.launch(intent)
                            true
                        } catch (e: Exception) {
                            fileUploadCallback = null
                            false
                        }
                    },
                    onDownloadRequested = { url, userAgent, contentDisposition, mimeType ->
                        handleDownload(url, userAgent, contentDisposition, mimeType)
                    },
                    onEnqueueHttpDownload = { url, fileName, mimeType, referer, userAgent ->
                        requestHttpDownloadWithConfirmation(
                            url = url,
                            userAgent = userAgent,
                            contentDisposition = null,
                            mimeType = mimeType,
                            suggestedFileName = fileName,
                            referer = referer
                        )
                    },
                    onRequestBlobDownload = { transferId, fileName, mimeType, referer ->
                        requestBlobDownloadWithConfirmation(
                            transferId = transferId,
                            fileName = fileName,
                            mimeType = mimeType,
                            referer = referer
                        )
                    },
                    onKeepAliveConfigChanged = { pwa, wv, enabled ->
                        updateKeepAliveSession(pwa, wv, enabled)
                    },
                    onWebNotificationPermissionRequest = { requestId ->
                        handleWebNotificationPermissionRequest(requestId)
                    },
                    onWebPermissionRequest = { request ->
                        handleWebPermissionRequest(request)
                    },
                    onGeolocationPermissionRequest = { origin, callback ->
                        handleGeolocationPermissionRequest(origin, callback)
                    },
                    onApplyTheme = { pwa, iconBitmap ->
                        applyTaskDescriptionAndOrientation(pwa, iconBitmap)
                    },
                    onBackPressed = { handleAppBackPressed() },
                    onClose = { handleFinishWithDoubleBack() }
                )
                DownloadConfirmDialog(
                    request = pendingDownloadRequest,
                    onConfirm = { resolveDownloadConfirmation(true) },
                    onCancel = { resolveDownloadConfirmation(false) }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    /**
     * 多级智能返回导航管道：
     * 1. 优先触发 WebView 原生历史回退 (canGoBack)
     * 2. 针对 SPA 单页应用，探测页面内置返回按钮、关闭抽屉底栏与派发 Escape / backbutton
     * 3. 根视图防误触：2 秒内连续按两次返回键才真正退出 PWA
     */
    fun handleAppBackPressed() {
        val wv = webView
        if (wv == null) {
            handleFinishWithDoubleBack()
            return
        }

        // 1. 历史栈回退
        if (wv.canGoBack()) {
            wv.goBack()
            return
        }

        // 2. 针对单页应用进行智能返回与关闭弹层探测
        val smartBackJs = """
            (function() {
                try {
                    // 检查页面左上角或顶部的返回/后退按钮并优先点击 (如 "< 行程", "返回" 等)
                    var backSelectors = [
                        'button[aria-label*="返回"]', 'button[aria-label*="Back"]',
                        'a[aria-label*="返回"]', 'a[aria-label*="Back"]',
                        '.nav-back', '.btn-back', '.back-button', '.back',
                        '.atlas-topbar button', '.workspace-topbar button',
                        '[data-action="back"]', '.navbar-back'
                    ];
                    for (var i = 0; i < backSelectors.length; i++) {
                        var btn = document.querySelector(backSelectors[i]);
                        if (btn && btn.offsetParent !== null && typeof btn.click === 'function') {
                            btn.click();
                            return 'clicked_button';
                        }
                    }

                    // 派发 Escape 键盘事件以尝试关闭模态框、抽屉与菜单
                    var escEvent = new KeyboardEvent('keydown', {
                        key: 'Escape',
                        code: 'Escape',
                        keyCode: 27,
                        which: 27,
                        bubbles: true,
                        cancelable: true
                    });
                    document.dispatchEvent(escEvent);
                    window.dispatchEvent(escEvent);

                    // 派发 Hybrid 标准 backbutton 事件
                    var backEvent = new Event('backbutton', { bubbles: true, cancelable: true });
                    document.dispatchEvent(backEvent);
                    window.dispatchEvent(backEvent);
                } catch(e) {}
                return 'none';
            })();
        """.trimIndent()

        wv.evaluateJavascript(smartBackJs) { result ->
            val clean = result?.replace("\"", "")?.trim()
            if (clean == "clicked_button") {
                // 成功触发网页内部返回按钮，无需退出应用
                return@evaluateJavascript
            }
            // 页面已无内部回退项，进入防误触双击退出
            handleFinishWithDoubleBack()
        }
    }

    private fun handleFinishWithDoubleBack() {
        val now = System.currentTimeMillis()
        if (now - lastBackPressTime < 2000L) {
            finish()
        } else {
            lastBackPressTime = now
            Toast.makeText(this, getString(R.string.container_double_back_exit), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val pwaId = extractPwaId(intent)
        if (pwaId > 0) {
            val repo = PwaRepository.getInstance(applicationContext)
            lifecycleScope.launch {
                repo.markOpened(pwaId)
            }
        }
    }

    private fun extractPwaId(intent: Intent?): Long {
        if (intent == null) return -1L
        val extraId = intent.getLongExtra(PwaShortcutManager.EXTRA_PWA_ID, -1L)
        if (extraId > 0) return extraId

        val uri = intent.data ?: return -1L
        if (uri.scheme == PwaShortcutManager.URI_SCHEME && uri.host == PwaShortcutManager.URI_HOST) {
            val pathSegments = uri.pathSegments
            if (!pathSegments.isNullOrEmpty()) {
                return pathSegments[0].toLongOrNull() ?: -1L
            }
        }
        return -1L
    }

    private fun applyTaskDescriptionAndOrientation(pwa: PwaItem, iconBitmap: Bitmap?) {
        // 设置独立窗口任务卡片的标题、图标与主题色 (Document-centric Tasks)
        val primaryColor = pwa.themeColor ?: AndroidColor.parseColor("#1C1B1F")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val builder = ActivityManager.TaskDescription.Builder()
                    .setLabel(pwa.displayName)
                    .setPrimaryColor(primaryColor)
                // Android 13+ 必须显式设置任务图标，否则多任务卡片会回退为宿主应用 (Zero PWA) 的默认图标
                if (iconBitmap != null) {
                    builder.setIcon(android.graphics.drawable.Icon.createWithBitmap(iconBitmap))
                }
                setTaskDescription(builder.build())
            } else {
                @Suppress("DEPRECATION")
                val td = ActivityManager.TaskDescription(pwa.displayName, iconBitmap, primaryColor)
                @Suppress("DEPRECATION")
                setTaskDescription(td)
            }
        } catch (_: Exception) {}

        // 设置屏幕方向
        when (pwa.orientation) {
            PwaItem.ORIENTATION_PORTRAIT -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            PwaItem.ORIENTATION_LANDSCAPE -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        // 处理全屏模式
        if (pwa.displayMode == PwaItem.DISPLAY_FULLSCREEN) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun handleDownload(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String
    ) {
        val trimmedUrl = url.trim()
        // blob:/data: 无法交给系统 DownloadManager，确认后交由页面脚本读取并分片回传保存
        if (PwaDownloadUtils.isBlobUrl(trimmedUrl) || PwaDownloadUtils.isDataUrl(trimmedUrl)) {
            val fileName = PwaDownloadUtils.resolveFileName(
                url = trimmedUrl,
                contentDisposition = contentDisposition,
                mimeType = mimeType
            )
            enqueueDownloadConfirmation(
                PendingDownloadRequest(
                    fileName = fileName,
                    mimeType = mimeType,
                    sourceHost = PwaDownloadUtils.extractHost(webView?.url),
                    isBlobOrData = true,
                    onConfirm = { triggerJsBlobDownload(trimmedUrl, fileName, mimeType) }
                )
            )
            return
        }
        if (!PwaDownloadUtils.isHttpUrl(trimmedUrl)) {
            Toast.makeText(
                this,
                getString(R.string.container_download_failed, trimmedUrl),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        requestHttpDownloadWithConfirmation(
            url = trimmedUrl,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = mimeType,
            referer = webView?.url
        )
    }

    /**
     * 下载前二次确认：HTTP(S) 链接在用户确认后交给系统 DownloadManager 下载。
     */
    private fun requestHttpDownloadWithConfirmation(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        suggestedFileName: String? = null,
        referer: String? = null
    ): Boolean {
        val trimmedUrl = url.trim()
        if (!PwaDownloadUtils.isHttpUrl(trimmedUrl)) return false
        // JS 桥接线程与 DownloadListener 都可能触发此入口，统一切回主线程处理界面与生命周期。
        runOnUiThread {
            val initialName = PwaDownloadUtils.resolveFileName(
                url = trimmedUrl,
                contentDisposition = contentDisposition,
                mimeType = mimeType,
                suggestedFileName = suggestedFileName
            )
            if (!PwaDownloadUtils.needsRemoteFileNameLookup(
                    url = trimmedUrl,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    suggestedFileName = suggestedFileName
                )
            ) {
                enqueueResolvedHttpDownloadWithConfirmation(
                    url = trimmedUrl,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    resolvedFileName = initialName,
                    referer = referer
                )
                return@runOnUiThread
            }

            Toast.makeText(this, R.string.download_resolving_file_info, Toast.LENGTH_SHORT).show()
            val cookie = try {
                CookieManager.getInstance().getCookie(trimmedUrl)
            } catch (_: Exception) {
                null
            }
            lifecycleScope.launch {
                val metadata = withContext(Dispatchers.IO) {
                    probeDownloadMetadata(
                        url = trimmedUrl,
                        userAgent = userAgent,
                        referer = referer,
                        cookie = cookie
                    )
                }
                if (isFinishing || isDestroyed) return@launch
                // 仅接受成功响应的响应头，避免把登录页/错误页的 HTML 类型当成真实文件类型。
                val usableMetadata = metadata?.takeIf { it.statusCode in 200..299 }
                val resolvedUrl = usableMetadata?.finalUrl ?: trimmedUrl
                val resolvedDisposition = usableMetadata?.contentDisposition ?: contentDisposition
                val resolvedMime = usableMetadata?.contentType ?: mimeType
                val resolvedName = PwaDownloadUtils.resolveFileName(
                    url = resolvedUrl,
                    contentDisposition = resolvedDisposition,
                    mimeType = resolvedMime,
                    suggestedFileName = suggestedFileName
                )
                enqueueResolvedHttpDownloadWithConfirmation(
                    url = trimmedUrl,
                    userAgent = userAgent,
                    contentDisposition = resolvedDisposition,
                    mimeType = resolvedMime,
                    resolvedFileName = resolvedName,
                    referer = referer
                )
            }
        }
        return true
    }

    private fun enqueueResolvedHttpDownloadWithConfirmation(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        resolvedFileName: String,
        referer: String?
    ) {
        val sourceHost = PwaDownloadUtils.extractHost(referer).ifBlank {
            PwaDownloadUtils.extractHost(url)
        }
        enqueueDownloadConfirmation(
            PendingDownloadRequest(
                fileName = resolvedFileName,
                mimeType = mimeType.orEmpty(),
                sourceHost = sourceHost,
                isBlobOrData = false,
                onConfirm = {
                    enqueueHttpDownloadWithPermission(
                        url = url,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition,
                        mimeType = mimeType,
                        suggestedFileName = resolvedFileName,
                        referer = referer
                    )
                }
            )
        )
    }

    /**
     * 仅当名称来源不可靠时探测响应头。优先使用 HEAD；服务器不支持 HEAD 时改用
     * Range: bytes=0-0 获取响应头并立即关闭，避免真正拉取完整文件。
     */
    private fun probeDownloadMetadata(
        url: String,
        userAgent: String?,
        referer: String?,
        cookie: String?
    ): RemoteDownloadMetadata? {
        val head = executeProbeRequest(
            url = url,
            head = true,
            range = null,
            userAgent = userAgent,
            referer = referer,
            cookie = cookie
        )
        if (head != null && !head.contentDisposition.isNullOrBlank()) return head
        val shouldTryRangeGet = head == null || head.statusCode == 405 || head.statusCode == 403 || head.statusCode == 501
        if (!shouldTryRangeGet) return head
        val rangeResult = executeProbeRequest(
            url = url,
            head = false,
            range = "bytes=0-0",
            userAgent = userAgent,
            referer = referer,
            cookie = cookie
        )
        return if (rangeResult != null &&
            (!rangeResult.contentDisposition.isNullOrBlank() || !rangeResult.contentType.isNullOrBlank())
        ) {
            rangeResult
        } else {
            rangeResult ?: head
        }
    }

    private fun executeProbeRequest(
        url: String,
        head: Boolean,
        range: String?,
        userAgent: String?,
        referer: String?,
        cookie: String?
    ): RemoteDownloadMetadata? {
        return try {
            val builder = Request.Builder().url(url)
            if (head) {
                builder.head()
            } else {
                builder.get()
                if (!range.isNullOrBlank()) builder.header("Range", range)
            }
            if (!userAgent.isNullOrBlank()) builder.header("User-Agent", userAgent)
            if (!referer.isNullOrBlank()) builder.header("Referer", referer)
            if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
            downloadProbeClient.newCall(builder.build()).execute().use { response ->
                RemoteDownloadMetadata(
                    finalUrl = response.request.url.toString(),
                    contentDisposition = response.header("Content-Disposition"),
                    contentType = response.header("Content-Type"),
                    statusCode = response.code
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 页面 blob:/data: 下载的二次确认；确认后回调页面脚本开始分片传输，
     * 取消则丢弃页面内存中的待下载数据。
     */
    private fun requestBlobDownloadWithConfirmation(
        transferId: String,
        fileName: String,
        mimeType: String,
        referer: String
    ): Boolean {
        if (transferId.isBlank()) return false
        val displayName = PwaDownloadUtils.resolveFileName(
            url = null,
            contentDisposition = null,
            mimeType = mimeType,
            suggestedFileName = fileName.takeIf { it.isNotBlank() }
        )
        val idArg = org.json.JSONObject.quote(transferId)
        enqueueDownloadConfirmation(
            PendingDownloadRequest(
                fileName = displayName,
                mimeType = mimeType,
                sourceHost = PwaDownloadUtils.extractHost(referer),
                isBlobOrData = true,
                onConfirm = {
                    webView?.evaluateJavascript(
                        "(function(){ if (typeof window.__zeroPwaStartPendingTransfer === 'function') { window.__zeroPwaStartPendingTransfer(" +
                            idArg + "); } })()",
                        null
                    )
                },
                onCancel = {
                    webView?.evaluateJavascript(
                        "(function(){ if (typeof window.__zeroPwaCancelPendingTransfer === 'function') { window.__zeroPwaCancelPendingTransfer(" +
                            idArg + "); } })()",
                        null
                    )
                }
            )
        )
        return true
    }

    private fun enqueueDownloadConfirmation(request: PendingDownloadRequest) {
        runOnUiThread {
            if (pendingDownloadRequest == null) {
                pendingDownloadRequest = request
            } else {
                pendingDownloadQueue.addLast(request)
            }
        }
    }

    private fun resolveDownloadConfirmation(approved: Boolean) {
        val current = pendingDownloadRequest ?: return
        pendingDownloadRequest = null
        if (approved) {
            current.onConfirm()
        } else {
            current.onCancel?.invoke()
        }
        val next = pendingDownloadQueue.removeFirstOrNull()
        if (next != null) {
            pendingDownloadRequest = next
        }
    }

    /**
     * 统一入口：Android 9 及以下如缺少存储权限，先申请权限并在授权后继续提交下载；
     * 其余情况直接交给 DownloadManager。可从任意线程调用，返回链接是否可下载。
     */
    private fun enqueueHttpDownloadWithPermission(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        suggestedFileName: String? = null,
        referer: String? = null
    ): Boolean {
        val trimmedUrl = url.trim()
        if (!PwaDownloadUtils.isHttpUrl(trimmedUrl)) return false
        runOnUiThread {
            val startDownload = {
                downloadManager.enqueueHttpDownload(
                    url = trimmedUrl,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    suggestedFileName = suggestedFileName,
                    referer = referer
                )
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                pendingDownloadAction = { startDownload() }
                androidx.core.app.ActivityCompat.requestPermissions(
                    this,
                    arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
                    REQUEST_CODE_WRITE_STORAGE
                )
            } else {
                startDownload()
            }
        }
        return true
    }

    /**
     * 将无法由 DownloadManager 直接处理的 blob:/data: 下载交由页面脚本读取后回传原生保存。
     */
    private fun triggerJsBlobDownload(url: String, fileName: String, mimeType: String) {
        val wv = webView
        if (wv == null) {
            Toast.makeText(
                this,
                getString(R.string.container_download_failed, "blob or data url"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val urlArg = org.json.JSONObject.quote(url)
        val nameArg = org.json.JSONObject.quote(fileName)
        val mimeArg = org.json.JSONObject.quote(mimeType)
        val invoke = "(function(){ if (typeof window.__zeroPwaHandleDownloadUrl === 'function') { window.__zeroPwaHandleDownloadUrl(" +
            urlArg + ", " + nameArg + ", " + mimeArg + "); return 'ok'; } return 'missing'; })()"
        wv.evaluateJavascript(invoke) { result ->
            if (result?.contains("missing") == true) {
                wv.evaluateJavascript(PwaDownloadScript.INTERCEPTOR_JS) {
                    wv.evaluateJavascript(
                        "window.__zeroPwaHandleDownloadUrl(" + urlArg + ", " + nameArg + ", " + mimeArg + ")",
                        null
                    )
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_WRITE_STORAGE) {
            val action = pendingDownloadAction
            pendingDownloadAction = null
            if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                action?.invoke()
            } else {
                Toast.makeText(
                    this,
                    getString(R.string.container_download_permission_denied),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        if (requestCode == REQUEST_CODE_NOTIFICATIONS) {
            val granted = PwaNotificationHelper.canPostNotifications(this) &&
                PwaNotificationHelper.isNotificationRuntimePermissionGranted(this)
            PwaNotificationHelper.recordNotificationPermissionResult(this, granted)
            val pending = pendingWebNotificationPermissionRequests.toList()
            pendingWebNotificationPermissionRequests.clear()
            pending.forEach { deliverWebNotificationPermission(it, granted) }
        }
        if (requestCode == REQUEST_CODE_WEB_MEDIA) {
            val active = activeWebMediaPermissionRequest
            activeWebMediaPermissionRequest = null
            if (active != null) {
                val denied = active.requiredPermissions.filterNot(::isPermissionGranted)
                if (denied.isEmpty()) {
                    grantWebPermissionRequest(active.request, active.resources)
                } else {
                    denyWebPermissionRequest(active.request)
                    showWebMediaPermissionDeniedToast(denied)
                }
            }
            processNextWebMediaPermissionRequest()
        }
        if (requestCode == REQUEST_CODE_WEB_LOCATION) {
            val active = activeWebLocationPermissionRequest
            activeWebLocationPermissionRequest = null
            if (active != null) {
                val granted = isLocationPermissionGranted()
                invokeGeolocationPermission(active.origin, active.callback, granted)
                if (!granted) {
                    Toast.makeText(
                        this,
                        getString(R.string.container_web_permission_location_denied),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            processNextWebLocationPermissionRequest()
        }
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
        val token = keepAliveSessionToken
        val pwa = keepAlivePwa
        if (pwa?.enableBackgroundKeepAlive == true && token != null && PwaKeepAliveCoordinator.isRegistered(token)) {
            PwaKeepAliveCoordinator.update(token, pwa)
        }
        dispatchForegroundReconnectionPulse()
    }

    override fun onPause() {
        super.onPause()
        try {
            CookieManager.getInstance().flush()
        } catch (_: Exception) {}
    }

    /**
     * 前台长连接自愈脉冲：
     * 当应用从 Android 后台返回前台时，主动派发网络恢复与可见性事件，
     * 并探测已处于 CLOSED 或假死状态的 WebSocket 连接，促发前端框架自愈重连。
     */
    private fun dispatchForegroundReconnectionPulse() {
        val wv = webView ?: return
        wv.postDelayed({
            wv.evaluateJavascript(PwaBackgroundScripts.RECONNECT_PULSE_JS, null)
        }, 200)
    }

    private fun updateKeepAliveSession(pwa: PwaItem, webView: WebView, enabled: Boolean) {
        keepAlivePwa = pwa
        if (!enabled) {
            keepAliveSessionToken?.let { PwaKeepAliveCoordinator.unregister(it) }
            keepAliveSessionToken = null
            return
        }
        val existing = keepAliveSessionToken
        if (existing == null || !PwaKeepAliveCoordinator.isRegistered(existing)) {
            keepAliveSessionToken = PwaKeepAliveCoordinator.register(this, pwa, webView)
        } else {
            PwaKeepAliveCoordinator.update(existing, pwa)
        }
    }

    private fun handleWebNotificationPermissionRequest(requestId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                deliverWebNotificationPermission(requestId, false)
                return
            }
            val shouldLaunchDialog = pendingWebNotificationPermissionRequests.isEmpty()
            pendingWebNotificationPermissionRequests.add(requestId)
            if (shouldLaunchDialog) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_CODE_NOTIFICATIONS)
            }
            return
        }
        deliverWebNotificationPermission(requestId, PwaNotificationHelper.canPostNotifications(this))
    }

    private fun isPermissionGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun isLocationPermissionGranted(): Boolean {
        return WebPermissionPolicy.isLocationPermissionGranted(
            isPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION),
            isPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    /**
     * 网页通过 getUserMedia 请求麦克风/摄像头时，先确保宿主 App 已获得对应 Android 运行时权限，
     * 再把授权结果交还给 WebView。缺少原生权限时仅调用 request.grant() 无法真正打开采集设备。
     */
    private fun handleWebPermissionRequest(request: PermissionRequest) {
        val resources = request.resources?.copyOf() ?: emptyArray()
        if (resources.isEmpty()) {
            denyWebPermissionRequest(request)
            return
        }
        val missing = WebPermissionPolicy.requiredCapturePermissions(resources.toList())
            .filterNot(::isPermissionGranted)
        if (missing.isEmpty()) {
            grantWebPermissionRequest(request, resources)
            return
        }
        pendingWebMediaPermissionRequests.addLast(
            PendingWebMediaPermissionRequest(request, resources, missing)
        )
        processNextWebMediaPermissionRequest()
    }

    private fun processNextWebMediaPermissionRequest() {
        if (activeWebMediaPermissionRequest != null) return
        while (true) {
            val next = pendingWebMediaPermissionRequests.removeFirstOrNull() ?: return
            val missing = WebPermissionPolicy.requiredCapturePermissions(next.resources.toList())
                .filterNot(::isPermissionGranted)
            if (missing.isEmpty()) {
                grantWebPermissionRequest(next.request, next.resources)
                continue
            }
            if (isFinishing || isDestroyed) {
                denyWebPermissionRequest(next.request)
                continue
            }
            activeWebMediaPermissionRequest = next
            try {
                ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQUEST_CODE_WEB_MEDIA)
            } catch (_: Exception) {
                activeWebMediaPermissionRequest = null
                denyWebPermissionRequest(next.request)
                continue
            }
            return
        }
    }

    private fun grantWebPermissionRequest(request: PermissionRequest, resources: Array<String>) {
        if (isFinishing || isDestroyed) {
            denyWebPermissionRequest(request)
            return
        }
        try {
            request.grant(resources)
        } catch (_: Exception) {
            denyWebPermissionRequest(request)
        }
    }

    private fun denyWebPermissionRequest(request: PermissionRequest) {
        try {
            request.deny()
        } catch (_: Exception) {}
    }

    private fun showWebMediaPermissionDeniedToast(deniedPermissions: List<String>) {
        val microphoneDenied = deniedPermissions.contains(Manifest.permission.RECORD_AUDIO)
        val cameraDenied = deniedPermissions.contains(Manifest.permission.CAMERA)
        val messageRes = when {
            microphoneDenied && cameraDenied -> R.string.container_web_permission_mic_camera_denied
            microphoneDenied -> R.string.container_web_permission_mic_denied
            cameraDenied -> R.string.container_web_permission_camera_denied
            else -> return
        }
        Toast.makeText(this, getString(messageRes), Toast.LENGTH_LONG).show()
    }

    /**
     * 定位回调同样需要 Android 运行时权限；Android 12+ 允许用户仅授予粗略位置，
     * 因此精确或粗略任一获批即可继续向网页提供定位。
     */
    private fun handleGeolocationPermissionRequest(origin: String, callback: GeolocationPermissions.Callback) {
        if (isLocationPermissionGranted()) {
            invokeGeolocationPermission(origin, callback, true)
            return
        }
        pendingWebLocationPermissionRequests.addLast(
            PendingWebLocationPermissionRequest(origin, callback)
        )
        processNextWebLocationPermissionRequest()
    }

    private fun processNextWebLocationPermissionRequest() {
        if (activeWebLocationPermissionRequest != null) return
        while (true) {
            val next = pendingWebLocationPermissionRequests.removeFirstOrNull() ?: return
            if (isLocationPermissionGranted()) {
                invokeGeolocationPermission(next.origin, next.callback, true)
                continue
            }
            if (isFinishing || isDestroyed) {
                invokeGeolocationPermission(next.origin, next.callback, false)
                continue
            }
            activeWebLocationPermissionRequest = next
            try {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    REQUEST_CODE_WEB_LOCATION
                )
            } catch (_: Exception) {
                activeWebLocationPermissionRequest = null
                invokeGeolocationPermission(next.origin, next.callback, false)
                continue
            }
            return
        }
    }

    private fun invokeGeolocationPermission(
        origin: String,
        callback: GeolocationPermissions.Callback,
        granted: Boolean
    ) {
        try {
            callback.invoke(origin, granted, false)
        } catch (_: Exception) {}
    }

    private fun deliverWebNotificationPermission(requestId: String, granted: Boolean) {
        val wv = webView ?: return
        val script = "(function(){ if (typeof window.__zeroPwaResolveNotificationPermission === 'function') { " +
            "window.__zeroPwaResolveNotificationPermission(" + org.json.JSONObject.quote(requestId) + ", " +
            (if (granted) "true" else "false") + "); } })()"
        wv.evaluateJavascript(script, null)
    }

    override fun onDestroy() {
        keepAliveSessionToken?.let { PwaKeepAliveCoordinator.unregister(it) }
        keepAliveSessionToken = null
        keepAlivePwa = null
        pendingWebNotificationPermissionRequests.clear()
        pendingWebMediaPermissionRequests.forEach { denyWebPermissionRequest(it.request) }
        pendingWebMediaPermissionRequests.clear()
        activeWebMediaPermissionRequest?.let { denyWebPermissionRequest(it.request) }
        activeWebMediaPermissionRequest = null
        pendingWebLocationPermissionRequests.forEach {
            invokeGeolocationPermission(it.origin, it.callback, false)
        }
        pendingWebLocationPermissionRequests.clear()
        activeWebLocationPermissionRequest?.let {
            invokeGeolocationPermission(it.origin, it.callback, false)
        }
        activeWebLocationPermissionRequest = null
        try {
            unregisterReceiver(languageReceiver)
        } catch (_: Exception) {}
        webView?.let {
            it.stopLoading()
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        webView = null
        super.onDestroy()
    }
}

// Keep native status-bar/cutout insets available to WebView. Compose still uses IME
// insets to resize its layout; this flag only disables whole-packet consumption.
internal fun createPwaComposeView(context: Context): ComposeView = ComposeView(context).apply {
    consumeWindowInsets = false
}

internal class StatusBarLuminanceBridge(private val onLuminanceReported: (Boolean) -> Unit) {
    @JavascriptInterface
    fun reportTopIsLight(isLight: Boolean) {
        onLuminanceReported(isLight)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PwaContainerScreen(
    pwaId: Long,
    onSetupWebView: (WebView) -> Unit,
    onOpenFileChooser: (ValueCallback<Array<Uri>>?, WebChromeClient.FileChooserParams?) -> Boolean,
    onDownloadRequested: (url: String, userAgent: String, contentDisposition: String, mimeType: String) -> Unit,
    onEnqueueHttpDownload: (url: String, fileName: String, mimeType: String, referer: String, userAgent: String) -> Boolean,
    onRequestBlobDownload: (transferId: String, fileName: String, mimeType: String, referer: String) -> Boolean,
    onKeepAliveConfigChanged: (PwaItem, WebView, Boolean) -> Unit,
    onWebNotificationPermissionRequest: (String) -> Unit,
    onWebPermissionRequest: (PermissionRequest) -> Unit,
    onGeolocationPermissionRequest: (String, GeolocationPermissions.Callback) -> Unit,
    onApplyTheme: (PwaItem, Bitmap?) -> Unit,
    onBackPressed: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val repo = remember { PwaRepository.getInstance(context) }

    var pwaItem by remember { mutableStateOf<PwaItem?>(null) }
    var iconBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var dynamicThemeColor by remember { mutableStateOf<Int?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }
    var currentTitle by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showMenu by remember { mutableStateOf(false) }

    LaunchedEffect(pwaId) {
        val item = repo.getById(pwaId)
        pwaItem = item
        if (item != null) {
            repo.markOpened(item.id)
            val bmp = repo.loadIconBitmap(item.iconPath)
            iconBitmap = bmp
            dynamicThemeColor = item.themeColor
            onApplyTheme(item, bmp)
        }
    }

    // 设置页修改的是同一个 Repository；已有任务窗口不能一直使用启动时的旧快照。
    LaunchedEffect(repo, pwaId) {
        repo.pwaList.collect { items ->
            items.firstOrNull { it.id == pwaId }?.let { pwaItem = it }
        }
    }

    // 网页返回键与侧滑手势导航监听：统一走多级智能调度器
    BackHandler(enabled = true) {
        onBackPressed()
    }

    val currentPwa = pwaItem
    if (currentPwa == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    var isSplashDismissed by remember(currentPwa.id) { mutableStateOf(!currentPwa.enableSplashScreen) }
    var isSplashTimeout by remember(currentPwa.id) { mutableStateOf(false) }

    fun dismissSplash() {
        if (!isSplashDismissed) {
            isSplashDismissed = true
        }
    }

    LaunchedEffect(currentPwa.id) {
        if (currentPwa.enableSplashScreen && !isSplashDismissed) {
            delay(10000L)
            if (!isSplashDismissed) {
                isSplashTimeout = true
            }
        }
    }

    // 单个 PWA 的后台保活开关变化时，注册/更新/注销保活会话
    LaunchedEffect(
        currentPwa.enableBackgroundKeepAlive,
        currentPwa.displayName,
        currentPwa.iconPath,
        webViewRef
    ) {
        val wv = webViewRef ?: return@LaunchedEffect
        onKeepAliveConfigChanged(currentPwa, wv, currentPwa.enableBackgroundKeepAlive)
    }

    // 计算状态栏颜色：用户手动配置的主题色具备最高优先级，其次使用网页动态提取色，最后回退系统色
    val effectiveColorInt = currentPwa.themeColor ?: dynamicThemeColor ?: MaterialTheme.colorScheme.surface.toArgb()
    val statusBarComposeColor = Color(effectiveColorInt)

    var sampledTopIsLight by remember { mutableStateOf<Boolean?>(null) }

    // 状态栏图标与文字深浅色智能自适应裁决：
    val isLightStatusBars = when (currentPwa.statusBarIconMode) {
        PwaItem.STATUS_BAR_ICON_DARK -> true  // 强制深色文字 (黑字，适合浅色页面/浅色地图)
        PwaItem.STATUS_BAR_ICON_LIGHT -> false // 强制浅色文字 (白字，适合暗黑夜间页面)
        else -> {
            // AUTO 自动智能模式：
            if (currentPwa.enableImmersiveStatusBar) {
                // 沉浸穿透模式：网页内容直接处于状态栏正下方
                // 优先使用页面顶部像素动态采样结果；未采样完成前优先默认深色字 (绝大多数现代网页/地图均为白底浅色 UI)
                sampledTopIsLight ?: currentPwa.backgroundColor?.let { ColorUtils.calculateLuminance(it) > 0.5 } ?: true
            } else {
                // 安全区隔离模式：根据状态栏着色条自身色彩亮度自适应反转
                ColorUtils.calculateLuminance(effectiveColorInt) > 0.5
            }
        }
    }

    DisposableEffect(isLightStatusBars) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = isLightStatusBars
        }
        onDispose {}
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = currentPwa.backgroundColor?.let { Color(it) } ?: MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {

            // 状态栏沉浸与安全区配置处理：
            // 1. 若关闭了沉浸式（开启安全区保护隔离）且非全屏：插入状态栏高度的保护条，将安全区隔离在 WebView 外
            // 2. 若开启了沉浸式（默认）：网页内容直接穿透状态栏，享受纯正沉浸式视觉
            if (!currentPwa.enableImmersiveStatusBar && currentPwa.displayMode != PwaItem.DISPLAY_FULLSCREEN) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(statusBarComposeColor)
                )
            }

            // 如果是 minimal-ui 模式显示原生轻量操作栏
            if (currentPwa.displayMode == PwaItem.DISPLAY_MINIMAL_UI) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (currentPwa.enableImmersiveStatusBar) Modifier.statusBarsPadding() else Modifier
                        )
                        .background(statusBarComposeColor)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                    Text(
                        text = currentTitle.ifBlank { currentPwa.displayName },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("返回主页") },
                                leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    webViewRef?.loadUrl(currentPwa.effectiveStartUrl)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("在浏览器中打开") },
                                leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl.ifBlank { currentPwa.effectiveStartUrl }))
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("复制当前链接") },
                                onClick = {
                                    showMenu = false
                                    clipboardManager.setText(AnnotatedString(currentUrl.ifBlank { currentPwa.effectiveStartUrl }))
                                    Toast.makeText(context, "链接已复制", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }

            // 网页加载细线进度指示器
            AnimatedVisibility(
                visible = isLoading && progress < 1f,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = currentPwa.themeColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val useDocumentStartJs = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                        WebView(ctx).apply {
                            configureViewportInsets()
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )

                            // 基础 WebSettings 配置
                            settings.apply {
                                javaScriptEnabled = currentPwa.enableJavaScript
                                domStorageEnabled = currentPwa.enableDomStorage
                                databaseEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                mediaPlaybackRequiresUserGesture = false
                                setSupportMultipleWindows(false)
                                cacheMode = WebSettings.LOAD_DEFAULT
                                allowFileAccess = false
                                allowContentAccess = true

                                // User-Agent 配置
                                when (currentPwa.userAgentMode) {
                                    PwaItem.UA_DESKTOP -> {
                                        userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                                    }
                                    PwaItem.UA_MOBILE -> {
                                        userAgentString = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"
                                    }
                                    else -> {}
                                }
                            }

                            // Cookie 管理，支持第三方 Cookie
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            // 注册状态栏视口明暗度双向响应桥接接口
                            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                            addJavascriptInterface(
                                StatusBarLuminanceBridge { isLight ->
                                    mainHandler.post {
                                        sampledTopIsLight = isLight
                                    }
                                },
                                "__zeroPwaStatusBarBridge"
                            )

                            // 注册下载桥接接口：供页面脚本回传 blob/data 下载并直接触发 http(s) 下载
                            addJavascriptInterface(
                                PwaDownloadJsBridge(
                                    PwaDownloadManager.getInstance(ctx),
                                    onEnqueueHttpDownload,
                                    onRequestBlobDownload
                                ),
                                "__zeroPwaDownloadBridge"
                            )

                            // 网页 Notification API 原生桥接：支持网页通知与权限申请
                            addJavascriptInterface(
                                PwaNotificationJsBridge(
                                    context = ctx.applicationContext,
                                    pwaId = currentPwa.id,
                                    pwaName = currentPwa.displayName,
                                    iconPath = currentPwa.iconPath,
                                    onPermissionRequest = onWebNotificationPermissionRequest
                                ),
                                "__zeroPwaNotificationBridge"
                            )

                            // 下载监听器
                            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                onDownloadRequested(url, userAgent, contentDisposition, mimeType)
                            }

                            // ChromeClient
                            webChromeClient = PwaChromeClient(
                                onProgressChangedListener = { p ->
                                    progress = p / 100f
                                    isLoading = p < 100
                                    if (p >= 70) {
                                        dismissSplash()
                                    }
                                },
                                onTitleReceivedListener = { title ->
                                    currentTitle = title
                                },
                                onFileChooserListener = onOpenFileChooser,
                                onPermissionRequestListener = onWebPermissionRequest,
                                onGeolocationPermissionListener = onGeolocationPermissionRequest
                            )

                            // WebViewClient
                            webViewClient = PwaWebViewClient(
                                context = ctx,
                                pwa = currentPwa,
                                onPageCommitVisibleListener = {
                                    dismissSplash()
                                },
                                onPageStartedListener = { url ->
                                    currentUrl = url
                                    isLoading = true
                                    errorMessage = null

                                    // 页面开始加载时注入；document-start 已注入时脚本内部幂等跳过，旧 WebView 由此兜底
                                    evaluateJavascript(PwaBackgroundScripts.PAGE_BOOTSTRAP_JS, null)

                                    // 注入下载拦截脚本，接管 blob:/data: 与带 download 属性的下载链接
                                    evaluateJavascript(PwaDownloadScript.INTERCEPTOR_JS, null)
                                },
                                onPageFinishedListener = { url ->
                                    currentUrl = url
                                    isLoading = false

                                    // 页面完成时再次幂等注入，覆盖脚本被页面重写或注入时机过早的情况
                                    evaluateJavascript(PwaBackgroundScripts.PAGE_BOOTSTRAP_JS, null)
                                    // 确保下载拦截脚本在页面完全就绪后依然生效（部分页面首帧注入时机较早会被覆盖）
                                    evaluateJavascript(PwaDownloadScript.INTERCEPTOR_JS, null)

                                    // 仅当用户未显式设置主题色时，才尝试提取页面动态更新的 theme-color
                                    if (currentPwa.themeColor == null) {
                                        evaluateJavascript(
                                            "(function() { var meta = document.querySelector('meta[name=theme-color]'); return meta ? meta.getAttribute('content') : ''; })()"
                                        ) { colorValue ->
                                            val cleanColor = colorValue?.replace("\"", "")?.trim()
                                            if (!cleanColor.isNullOrBlank()) {
                                                val parsed = PwaManifestParser.parseColorSafely(cleanColor)
                                                if (parsed != null) {
                                                    dynamicThemeColor = parsed
                                                }
                                            }
                                        }
                                    }

                                    // 沉浸穿透模式下：全生命周期实时智能感知网页顶部视口背景色变动 (滚动、DOM突变、模式切换与单页路由)
                                    if (currentPwa.enableImmersiveStatusBar && currentPwa.statusBarIconMode == PwaItem.STATUS_BAR_ICON_AUTO) {
                                        val dynamicLuminanceWatcherJs = """
                                            (function() {
                                                if (window.__zeropwa_luminance_watcher_installed) return;
                                                window.__zeropwa_luminance_watcher_installed = true;

                                                var lastIsLight = null;

                                                function parseRgbColor(colorStr) {
                                                    if (!colorStr || colorStr === 'transparent' || colorStr.indexOf('rgba(0, 0, 0, 0)') > -1) return null;
                                                    var match = colorStr.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/);
                                                    if (match) {
                                                        var a = match[4] !== undefined ? parseFloat(match[4]) : 1;
                                                        if (a < 0.2) return null;
                                                        return {
                                                            r: parseInt(match[1], 10),
                                                            g: parseInt(match[2], 10),
                                                            b: parseInt(match[3], 10)
                                                        };
                                                    }
                                                    if (colorStr.indexOf('#') === 0) {
                                                        var hex = colorStr.substring(1);
                                                        if (hex.length === 3) hex = hex[0]+hex[0]+hex[1]+hex[1]+hex[2]+hex[2];
                                                        if (hex.length === 6) {
                                                            return {
                                                                r: parseInt(hex.substring(0, 2), 16),
                                                                g: parseInt(hex.substring(2, 4), 16),
                                                                b: parseInt(hex.substring(4, 6), 16)
                                                            };
                                                        }
                                                    }
                                                    return null;
                                                }

                                                function checkTopLuminance() {
                                                    try {
                                                        var x = window.innerWidth / 2;
                                                        var y = 20;
                                                        var el = document.elementFromPoint(x, y);
                                                        var rgb = null;
                                                        while (el && el !== document.documentElement) {
                                                            var s = window.getComputedStyle(el);
                                                            rgb = parseRgbColor(s.backgroundColor);
                                                            if (rgb) break;
                                                            el = el.parentElement;
                                                        }
                                                        if (!rgb) {
                                                            rgb = parseRgbColor(window.getComputedStyle(document.body).backgroundColor);
                                                        }
                                                        if (!rgb) {
                                                            rgb = parseRgbColor(window.getComputedStyle(document.documentElement).backgroundColor);
                                                        }
                                                        // 默认无背景时按浅色处理
                                                        var isLight = true;
                                                        if (rgb) {
                                                            var lum = (rgb.r * 299 + rgb.g * 587 + rgb.b * 114) / 1000;
                                                            isLight = lum > 130;
                                                        }
                                                        if (isLight !== lastIsLight) {
                                                            lastIsLight = isLight;
                                                            if (window.__zeroPwaStatusBarBridge && typeof window.__zeroPwaStatusBarBridge.reportTopIsLight === 'function') {
                                                                window.__zeroPwaStatusBarBridge.reportTopIsLight(isLight);
                                                            }
                                                        }
                                                    } catch(e) {}
                                                }

                                                // 1. 立即检测
                                                checkTopLuminance();

                                                // 2. 页面滚动实时侦听 (带 80ms 节流)
                                                var scrollTimer = null;
                                                window.addEventListener('scroll', function() {
                                                    if (scrollTimer) return;
                                                    scrollTimer = setTimeout(function() {
                                                        scrollTimer = null;
                                                        checkTopLuminance();
                                                    }, 80);
                                                }, { passive: true });

                                                // 3. 单页路由与 hash 变化侦听
                                                window.addEventListener('popstate', checkTopLuminance);
                                                window.addEventListener('hashchange', checkTopLuminance);

                                                // 4. DOM 突变/样式变动/暗黑模式切换侦听
                                                var observerTimer = null;
                                                var observer = new MutationObserver(function() {
                                                    if (observerTimer) return;
                                                    observerTimer = setTimeout(function() {
                                                        observerTimer = null;
                                                        checkTopLuminance();
                                                    }, 120);
                                                });
                                                observer.observe(document.documentElement, {
                                                    childList: true,
                                                    subtree: true,
                                                    attributes: true,
                                                    attributeFilter: ['class', 'style', 'data-theme']
                                                });
                                            })();
                                        """.trimIndent()
                                        evaluateJavascript(dynamicLuminanceWatcherJs, null)
                                    }
                                    // 确保页面聚焦输入框时，自动平滑滚动到视口舒适可见区域，防止软键盘遮挡
                                    val focusAdjustJs = """
                                        (function() {
                                            if (window.__zeropwa_focus_listener_attached) return;
                                            window.__zeropwa_focus_listener_attached = true;
                                            window.addEventListener('focusin', function(e) {
                                                var t = e.target;
                                                if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || t.isContentEditable)) {
                                                    setTimeout(function() {
                                                        try {
                                                            t.scrollIntoView({ behavior: 'smooth', block: 'center' });
                                                        } catch(err) {
                                                            try { t.scrollIntoView(false); } catch(e2) {}
                                                        }
                                                    }, 300);
                                                }
                                            }, true);
                                        })()
                                    """.trimIndent()
                                    evaluateJavascript(focusAdjustJs, null)
                                    dismissSplash()
                                },
                                onErrorReceivedListener = { err ->
                                    errorMessage = err
                                    isLoading = false
                                    dismissSplash()
                                }
                            )

                            if (useDocumentStartJs) {
                                try {
                                    WebViewCompat.addDocumentStartJavaScript(
                                        this,
                                        PwaBackgroundScripts.PAGE_BOOTSTRAP_JS + "\n" + PwaDownloadScript.INTERCEPTOR_JS,
                                        setOf("*")
                                    )
                                } catch (_: Exception) {}
                            }
                            onSetupWebView(this)
                            webViewRef = this
                            // 页面创建时应用仍在前台，先注册会话，避免用户立即切后台时受 Android 12+ 后台启动前台服务限制
                            if (currentPwa.enableBackgroundKeepAlive) {
                                onKeepAliveConfigChanged(currentPwa, this, true)
                            }
                            loadUrl(currentPwa.effectiveStartUrl)
                        }
                    },
                    update = {}
                )

                // 错误提示蒙层
                if (errorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.container_page_failed),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            androidx.compose.material3.Button(onClick = {
                                errorMessage = null
                                webViewRef?.reload()
                            }) {
                                Text(stringResource(R.string.container_retry))
                            }
                        }
                    }
                }

                // 品牌启动过渡屏 (彻底消灭白屏，首帧绘制完成平滑淡出，超时支持一键重试)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isSplashDismissed,
                    enter = fadeIn(),
                    exit = fadeOut(animationSpec = tween(380))
                ) {
                    PwaSplashScreen(
                        pwa = currentPwa,
                        iconBitmap = iconBitmap,
                        isTimeout = isSplashTimeout,
                        onRetry = {
                            isSplashTimeout = false
                            webViewRef?.reload()
                        },
                        onDismiss = {
                            dismissSplash()
                        }
                    )
                }

                // 贴边灵动悬浮手柄 (支持单独按 PWA 配置开启/关闭，无操作自动半隐形，解决随时刷新与快捷操作需求)
                if (currentPwa.enableFloatingToolHandle) {
                    val browserFailMsg = stringResource(R.string.container_cannot_open_browser)
                    FloatingEdgeToolHandle(
                        onReload = { webViewRef?.reload() },
                        onGoHome = { webViewRef?.loadUrl(currentPwa.effectiveStartUrl) },
                        onOpenInBrowser = {
                            try {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(webViewRef?.url ?: currentUrl.ifBlank { currentPwa.effectiveStartUrl })
                                )
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, browserFailMsg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        currentUrl = { webViewRef?.url ?: currentUrl.ifBlank { currentPwa.effectiveStartUrl } }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadConfirmDialog(
    request: PendingDownloadRequest?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val current = request ?: return
    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            ExpressiveIconBadge(
                icon = Icons.Default.Download,
                size = 48.dp,
                iconSize = 24.dp,
                shape = RoundedCornerShape(18.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.download_confirm_title),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.download_confirm_message, current.fileName),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (current.sourceHost.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.download_confirm_source, current.sourceHost),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (current.isBlobOrData) {
                        stringResource(R.string.download_confirm_blob_note)
                    } else {
                        stringResource(R.string.download_confirm_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, shape = CircleShape) {
                Text(stringResource(R.string.download_confirm_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, shape = CircleShape) {
                Text(stringResource(R.string.download_confirm_cancel))
            }
        }
    )
}
