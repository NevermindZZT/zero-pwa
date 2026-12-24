package com.letter.zeropwa.ui.container

/**
 * 注入到 WebView 页面的下载拦截脚本。
 *
 * 现代 Web 应用大量使用 fetch + Blob + URL.createObjectURL 生成文件后通过
 * <a download> 触发下载；Android WebView 无法把 blob:/data: 地址交给
 * DownloadManager，并且原生的非 http(s) 协议拦截还会把这类链接直接吞掉。
 * 脚本在捕获阶段接管带 download 属性的链接：
 *  - blob:/data: 读取为 Base64 分片后经 __zeroPwaDownloadBridge 交给原生保存；
 *  - http(s) 链接直接交给原生 DownloadManager，并携带 Cookie / Referer / UA；
 *  - 记录 URL.createObjectURL 生成的 Blob/File 名称与 MIME，补齐页面未显式提供
 *    download 名称时的文件名信息；脚本支持注入到 iframe 中。
 */
object PwaDownloadScript {

    val INTERCEPTOR_JS: String = """
(function() {
    if (window.__zeroPwaDownloadInterceptorInstalled) return;
    window.__zeroPwaDownloadInterceptorInstalled = true;

    var blobMetadata = Object.create(null);
    try {
        if (window.URL && typeof window.URL.createObjectURL === 'function') {
            var originalCreateObjectURL = window.URL.createObjectURL;
            window.URL.createObjectURL = function(obj) {
                var url = originalCreateObjectURL.apply(window.URL, arguments);
                try {
                    blobMetadata[url] = {
                        name: (obj && typeof obj.name === 'string') ? obj.name : '',
                        type: (obj && typeof obj.type === 'string') ? obj.type : ''
                    };
                } catch (e) {}
                return url;
            };
        }
        if (window.URL && typeof window.URL.revokeObjectURL === 'function') {
            var originalRevokeObjectURL = window.URL.revokeObjectURL;
            window.URL.revokeObjectURL = function(url) {
                try { if (url) delete blobMetadata[url]; } catch (e) {}
                return originalRevokeObjectURL.apply(window.URL, arguments);
            };
        }
    } catch (e) {}

    function bridge() {
        try {
            if (window.__zeroPwaDownloadBridge && typeof window.__zeroPwaDownloadBridge.begin === 'function') {
                return window.__zeroPwaDownloadBridge;
            }
        } catch (e) {}
        return null;
    }

    function safeName(name, fallback) {
        var n = (name || '').replace(/^.*[\\/]/, '').trim();
        n = n.replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_').replace(/^[. ]+|[. ]+$/g, '');
        if (!n) n = fallback || ('download-' + Date.now());
        if (n.length > 180) {
            var dot = n.lastIndexOf('.');
            if (dot > 0 && n.length - dot <= 17) {
                n = n.substring(0, 180 - (n.length - dot)) + n.substring(dot);
            } else {
                n = n.substring(0, 180);
            }
        }
        return n;
    }

    function cleanMime(mime) {
        if (!mime) return 'application/octet-stream';
        var idx = mime.indexOf(';');
        if (idx > 0) mime = mime.substring(0, idx);
        mime = mime.trim().toLowerCase();
        if (!/^[a-z0-9.+-]+\/[a-z0-9.+-]+$/.test(mime)) return 'application/octet-stream';
        return mime;
    }

    function dataUrlMime(url) {
        try {
            if (!url || url.indexOf('data:') !== 0) return '';
            var comma = url.indexOf(',');
            var meta = url.substring(5, comma >= 0 ? comma : url.length);
            return meta.split(';')[0] || '';
        } catch (e) {
            return '';
        }
    }

    function transferBase64(base64, fileName, mimeType, sourceUrl) {
        var b = bridge();
        if (!b) return false;
        var token = '';
        try {
            token = b.begin(safeName(fileName), cleanMime(mimeType), sourceUrl || '');
            if (!token) return false;
            var chunkSize = 256 * 1024;
            for (var i = 0; i < base64.length; i += chunkSize) {
                if (!b.appendChunk(token, base64.substring(i, i + chunkSize))) {
                    try { b.fail(token); } catch (e1) {}
                    return false;
                }
            }
            b.finish(token);
            return true;
        } catch (e) {
            try { if (token) b.fail(token); } catch (e2) {}
            return false;
        }
    }

    function downloadBlobUrl(blobUrl, fileName, mimeType, sourceUrl) {
        try {
            var xhr = new XMLHttpRequest();
            xhr.open('GET', blobUrl, true);
            xhr.responseType = 'blob';
            xhr.onload = function() {
                try {
                    var blob = xhr.response;
                    if (!blob) return;
                    var reader = new FileReader();
                    reader.onload = function() {
                        try {
                            var result = reader.result || '';
                            var comma = result.indexOf(',');
                            var base64 = comma >= 0 ? result.substring(comma + 1) : '';
                            transferBase64(base64, fileName, mimeType || blob.type, sourceUrl || blobUrl);
                        } catch (e) {}
                    };
                    reader.onerror = function() {};
                    reader.readAsDataURL(blob);
                } catch (e) {}
            };
            xhr.onerror = function() {};
            xhr.send();
        } catch (e) {}
    }

    function downloadDataUrl(dataUrl, fileName, mimeType, sourceUrl) {
        try {
            var comma = dataUrl.indexOf(',');
            if (comma < 0) return;
            var meta = dataUrl.substring(5, comma);
            var dataPart = dataUrl.substring(comma + 1);
            var mime = mimeType || meta.split(';')[0] || 'application/octet-stream';
            if (/;base64/i.test(meta)) {
                transferBase64(dataPart, fileName, mime, sourceUrl || dataUrl);
            } else {
                var decoded = decodeURIComponent(dataPart);
                var bytes = new Uint8Array(decoded.length);
                for (var i = 0; i < decoded.length; i++) bytes[i] = decoded.charCodeAt(i) & 0xff;
                var bin = '';
                for (var j = 0; j < bytes.length; j++) bin += String.fromCharCode(bytes[j]);
                transferBase64(btoa(bin), fileName, mime, sourceUrl || dataUrl);
            }
        } catch (e) {}
    }

    function handleDownloadUrl(rawUrl, fileName, mimeType) {
        try {
            if (!rawUrl) return;
            var urlStr = String(rawUrl);
            if (urlStr.indexOf('blob:') === 0) {
                downloadBlobUrl(urlStr, fileName, mimeType, urlStr);
            } else if (urlStr.indexOf('data:') === 0) {
                downloadDataUrl(urlStr, fileName, mimeType, urlStr);
            }
        } catch (e) {}
    }
    window.__zeroPwaHandleDownloadUrl = handleDownloadUrl;

    var pendingTransfers = {};
    var nextTransferId = 1;

    function requestConfirmedTransfer(url, fileName, mimeType) {
        var b = bridge();
        if (!b || typeof b.requestBlobDownload !== 'function') return false;
        var id = 'blob_' + (nextTransferId++);
        var name = safeName(fileName);
        var mime = cleanMime(mimeType);
        var entry = {
            fileName: name,
            mimeType: mime,
            state: 'loading',
            approved: false,
            base64: null,
            isData: false,
            dataUrl: null,
            sourceUrl: url
        };
        pendingTransfers[id] = entry;

        // 点击瞬间立刻读取 Blob 内容，避免页面在点击后立刻 revokeObjectURL 导致数据丢失
        var startIfReady = function() {
            try {
                if (!pendingTransfers[id] || !entry.approved) return;
                if (entry.state === 'ready' && !entry.isData) {
                    delete pendingTransfers[id];
                    transferBase64(entry.base64, entry.fileName, entry.mimeType, entry.sourceUrl);
                } else if (entry.state === 'error') {
                    delete pendingTransfers[id];
                }
            } catch (e) {}
        };
        entry.tryStart = startIfReady;

        if (url.indexOf('data:') === 0) {
            entry.isData = true;
            entry.dataUrl = url;
            entry.state = 'ready';
        } else if (url.indexOf('blob:') === 0) {
            try {
                var xhr = new XMLHttpRequest();
                xhr.open('GET', url, true);
                xhr.responseType = 'blob';
                xhr.onload = function() {
                    try {
                        var blob = xhr.response;
                        if (!blob) {
                            entry.state = 'error';
                            startIfReady();
                            return;
                        }
                        if (blob.type) {
                            entry.mimeType = cleanMime(blob.type);
                        }
                        var reader = new FileReader();
                        reader.onload = function() {
                            try {
                                var result = reader.result || '';
                                var comma = result.indexOf(',');
                                entry.base64 = comma >= 0 ? result.substring(comma + 1) : '';
                                entry.state = 'ready';
                            } catch (e) {
                                entry.state = 'error';
                            }
                            startIfReady();
                        };
                        reader.onerror = function() {
                            entry.state = 'error';
                            startIfReady();
                        };
                        reader.readAsDataURL(blob);
                    } catch (e) {
                        entry.state = 'error';
                        startIfReady();
                    }
                };
                xhr.onerror = function() {
                    entry.state = 'error';
                    startIfReady();
                };
                xhr.send();
            } catch (e) {
                entry.state = 'error';
            }
        } else {
            delete pendingTransfers[id];
            return false;
        }

        try {
            var ok = b.requestBlobDownload(id, name, mime, location.href || '');
            if (!ok) {
                delete pendingTransfers[id];
                return false;
            }
            return true;
        } catch (e) {
            delete pendingTransfers[id];
            return false;
        }
    }

    window.__zeroPwaStartPendingTransfer = function(id) {
        try {
            var entry = pendingTransfers[id];
            if (!entry) return false;
            entry.approved = true;
            if (entry.isData) {
                delete pendingTransfers[id];
                downloadDataUrl(entry.dataUrl, entry.fileName, entry.mimeType, entry.dataUrl);
                return true;
            }
            if (entry.tryStart) entry.tryStart();
            return true;
        } catch (e) {
            return false;
        }
    };

    window.__zeroPwaCancelPendingTransfer = function(id) {
        try { delete pendingTransfers[id]; } catch (e) {}
    };

    document.addEventListener('click', function(event) {
        try {
            var anchor = null;
            var path = null;
            try { path = event.composedPath ? event.composedPath() : null; } catch (e) {}
            if (path) {
                for (var i = 0; i < path.length; i++) {
                    var node = path[i];
                    if (node && node.tagName && String(node.tagName).toUpperCase() === 'A' && typeof node.getAttribute === 'function') {
                        anchor = node;
                        break;
                    }
                }
            }
            if (!anchor) {
                var target = event.target;
                anchor = (target && target.closest) ? target.closest('a[href]') : null;
            }
            if (!anchor) return;
            if (!anchor.hasAttribute('download')) return;
            var href = anchor.getAttribute('href') || '';
            if (!href) return;

            var absUrl = href;
            try { absUrl = new URL(href, location.href).href; } catch (e) {}

            var isBlob = absUrl.indexOf('blob:') === 0;
            var isData = absUrl.indexOf('data:') === 0;
            var explicitName = anchor.getAttribute('download') || '';
            var meta = blobMetadata[absUrl] || null;
            var suggestedName = explicitName || (meta && meta.name) || '';
            var mimeType = anchor.getAttribute('type') || (meta && meta.type) || (isData ? dataUrlMime(absUrl) : '') || '';
            if (isBlob || isData) {
                event.preventDefault();
                event.stopPropagation();
                var requested = requestConfirmedTransfer(
                    absUrl,
                    suggestedName,
                    mimeType
                );
                if (!requested) {
                    // 桥接不可用时降级为直接保存，避免点击完全无响应
                    handleDownloadUrl(absUrl, suggestedName, mimeType);
                }
                return;
            }

            if (absUrl.indexOf('http://') === 0 || absUrl.indexOf('https://') === 0) {
                var b = bridge();
                if (b && typeof b.enqueueUrl === 'function') {
                    var ok = b.enqueueUrl(
                        absUrl,
                        suggestedName,
                        mimeType,
                        location.href,
                        navigator.userAgent || ''
                    );
                    if (ok) {
                        event.preventDefault();
                        event.stopPropagation();
                    }
                }
            }
        } catch (e) {}
    }, true);
})();
""".trimIndent()
}
