package com.letter.zeropwa.ui.container

/**
 * 注入到 WebView 页面的下载拦截脚本。
 *
 * 现代 Web 应用大量使用 fetch + Blob + URL.createObjectURL 生成文件后通过
 * <a download> 触发下载；Android WebView 无法把 blob:/data: 地址交给
 * DownloadManager，并且原生的非 http(s) 协议拦截还会把这类链接直接吞掉。
 * 脚本在捕获阶段接管带 download 属性的链接：
 *  - blob:/data: 读取为 Base64 分片后经 __zeroPwaDownloadBridge 交给原生保存；
 *  - http(s) 链接直接交给原生 DownloadManager，并携带 Cookie / Referer / UA。
 */
object PwaDownloadScript {

    val INTERCEPTOR_JS: String = """
(function() {
    if (window.__zeroPwaDownloadInterceptorInstalled) return;
    window.__zeroPwaDownloadInterceptorInstalled = true;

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
        if (n.length > 180) n = n.substring(0, 180);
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

    document.addEventListener('click', function(event) {
        try {
            var target = event.target;
            var anchor = (target && target.closest) ? target.closest('a[href]') : null;
            if (!anchor) return;
            if (!anchor.hasAttribute('download')) return;
            var href = anchor.getAttribute('href') || '';
            if (!href) return;

            var absUrl = href;
            try { absUrl = new URL(href, location.href).href; } catch (e) {}

            var isBlob = absUrl.indexOf('blob:') === 0;
            var isData = absUrl.indexOf('data:') === 0;
            if (isBlob || isData) {
                event.preventDefault();
                event.stopPropagation();
                handleDownloadUrl(absUrl, anchor.getAttribute('download') || '', anchor.getAttribute('type') || '');
                return;
            }

            if (absUrl.indexOf('http://') === 0 || absUrl.indexOf('https://') === 0) {
                var b = bridge();
                if (b && typeof b.enqueueUrl === 'function') {
                    var ok = b.enqueueUrl(
                        absUrl,
                        anchor.getAttribute('download') || '',
                        anchor.getAttribute('type') || '',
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
