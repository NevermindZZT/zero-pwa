package com.letter.zeropwa.keepalive

/**
 * 注入到 PWA 页面中的后台运行辅助脚本。
 * 使用 document-start 注入时由 WebViewCompat.addDocumentStartJavaScript 执行，
 * 不支持该能力时回退到 onPageStarted/onPageFinished 注入。
 */
object PwaBackgroundScripts {

    val WEBSOCKET_HOOK_JS = """
        (function() {
            if (window.top !== window) return;
            if (window.__zeropwa_ws_hooked) return;
            window.__zeropwa_ws_hooked = true;
            window.__zeropwa_active_websockets = window.__zeropwa_active_websockets || [];
            var OrigWS = window.WebSocket;
            if (!OrigWS) return;
            window.WebSocket = function(url, protocols) {
                var ws = protocols !== undefined ? new OrigWS(url, protocols) : new OrigWS(url);
                var ref = { ws: ws, url: url, time: Date.now() };
                window.__zeropwa_active_websockets.push(ref);
                ws.addEventListener('close', function() {
                    var i = window.__zeropwa_active_websockets.indexOf(ref);
                    if (i > -1) window.__zeropwa_active_websockets.splice(i, 1);
                });
                return ws;
            };
            window.WebSocket.prototype = OrigWS.prototype;
            window.WebSocket.CONNECTING = OrigWS.CONNECTING;
            window.WebSocket.OPEN = OrigWS.OPEN;
            window.WebSocket.CLOSING = OrigWS.CLOSING;
            window.WebSocket.CLOSED = OrigWS.CLOSED;
        })();
    """.trimIndent()

    val NOTIFICATION_SHIM_JS = """
        (function() {
            if (window.top !== window) return;
            var bridge = window.__zeroPwaNotificationBridge;
            if (!bridge) return;
            if (window.__zeropwa_notification_shim) return;
            window.__zeropwa_notification_shim = true;

            var seq = 0;
            var pendingRequests = {};

            function resolveRequest(id, granted) {
                var callback = pendingRequests[id];
                if (!callback) return;
                delete pendingRequests[id];
                try { callback(!!granted); } catch (e) {}
            }

            window.__zeroPwaResolveNotificationPermission = function(id, granted) {
                resolveRequest(String(id), !!granted);
            };

            function emit(target, type) {
                var event;
                try { event = new Event(type); } catch (e) { event = { type: type }; }
                try {
                    var handler = target['on' + type];
                    if (typeof handler === 'function') handler.call(target, event);
                } catch (e) {}
                var listeners = (target.__zeropwaListeners && target.__zeropwaListeners[type]) || [];
                listeners = listeners.slice();
                for (var i = 0; i < listeners.length; i++) {
                    try { listeners[i].call(target, event); } catch (e) {}
                }
            }

            function ZeroPwaNotification(title, options) {
                if (!(this instanceof ZeroPwaNotification)) {
                    throw new TypeError("Failed to construct 'Notification': Please use the 'new' operator.");
                }
                options = options || {};
                if (String(bridge.getPermission()) !== 'granted') {
                    throw new TypeError("Failed to construct 'Notification': Notifications are not allowed.");
                }
                this.title = String(title);
                this.body = options.body === undefined ? '' : String(options.body);
                this.icon = options.icon === undefined ? '' : String(options.icon);
                this.tag = options.tag === undefined ? '' : String(options.tag);
                this.silent = !!options.silent;
                try { this.data = options.data === undefined ? null : options.data; } catch (e) { this.data = null; }
                this.onclick = null;
                this.onshow = null;
                this.onclose = null;
                this.onerror = null;
                this.__zeropwaListeners = {};
                this.__zeropwaClosed = false;
                var key;
                if (this.tag) key = 'tag_' + this.tag;
                else key = 'id_' + (++seq) + '_' + Date.now();
                this.__zeropwaKey = key;
                try {
                    bridge.show(key, this.title, this.body, this.silent);
                } catch (e) {
                    emit(this, 'error');
                    return;
                }
                var self = this;
                setTimeout(function() {
                    if (!self.__zeropwaClosed) emit(self, 'show');
                }, 0);
            }

            ZeroPwaNotification.prototype.addEventListener = function(type, listener) {
                if (typeof listener !== 'function') return;
                this.__zeropwaListeners[type] = this.__zeropwaListeners[type] || [];
                if (this.__zeropwaListeners[type].indexOf(listener) === -1) {
                    this.__zeropwaListeners[type].push(listener);
                }
            };
            ZeroPwaNotification.prototype.removeEventListener = function(type, listener) {
                var list = this.__zeropwaListeners[type];
                if (!list) return;
                var index = list.indexOf(listener);
                if (index > -1) list.splice(index, 1);
            };
            ZeroPwaNotification.prototype.dispatchEvent = function(event) {
                if (!event || !event.type) return false;
                var type = event.type;
                var listeners = (this.__zeropwaListeners[type] || []).slice();
                var handler = this['on' + type];
                if (typeof handler === 'function') {
                    try { handler.call(this, event); } catch (e) {}
                }
                for (var i = 0; i < listeners.length; i++) {
                    try { listeners[i].call(this, event); } catch (e) {}
                }
                return true;
            };
            ZeroPwaNotification.prototype.close = function() {
                if (this.__zeropwaClosed) return;
                this.__zeropwaClosed = true;
                try { bridge.close(this.__zeropwaKey); } catch (e) {}
                emit(this, 'close');
            };

            try {
                Object.defineProperty(ZeroPwaNotification, 'permission', {
                    configurable: true,
                    enumerable: true,
                    get: function() { return String(bridge.getPermission()); }
                });
            } catch (e) {}
            ZeroPwaNotification.maxActions = 2;
            ZeroPwaNotification.requestPermission = function(callback) {
                return new Promise(function(resolve) {
                    var id = 'req_' + (++seq) + '_' + Date.now();
                    pendingRequests[id] = function(granted) {
                        var result = granted ? 'granted' : 'denied';
                        try {
                            if (typeof callback === 'function') callback(result);
                        } catch (e) {}
                        resolve(result);
                    };
                    try {
                        bridge.requestPermission(id);
                    } catch (e) {
                        delete pendingRequests[id];
                        var result = 'denied';
                        try { if (typeof callback === 'function') callback(result); } catch (err) {}
                        resolve(result);
                    }
                });
            };

            try {
                Object.defineProperty(window, 'Notification', {
                    configurable: true,
                    writable: true,
                    value: ZeroPwaNotification
                });
            } catch (e) {
                try { window.Notification = ZeroPwaNotification; } catch (err) {}
            }
        })();
    """.trimIndent()

    val PAGE_BOOTSTRAP_JS: String = WEBSOCKET_HOOK_JS + "\n" + NOTIFICATION_SHIM_JS

    val RECONNECT_PULSE_JS = """
        (function() {
            try {
                window.dispatchEvent(new Event('online'));
                document.dispatchEvent(new Event('visibilitychange'));
                window.dispatchEvent(new Event('focus'));

                if (window.__zeropwa_active_websockets && Array.isArray(window.__zeropwa_active_websockets)) {
                    window.__zeropwa_active_websockets.slice().forEach(function(item) {
                        if (!item || !item.ws) return;
                        var ws = item.ws;
                        if (ws.readyState === 2 || ws.readyState === 3) {
                            try {
                                if (typeof ws.onerror === 'function') ws.onerror(new Event('error'));
                                if (typeof ws.onclose === 'function') {
                                    ws.onclose(new CloseEvent('close', { wasClean: false, code: 1006, reason: 'ZeroPwa Wakeup' }));
                                }
                            } catch (e) {}
                        } else if (ws.readyState === 1) {
                            try { ws.send(''); } catch (e) {}
                        }
                    });
                }
            } catch (err) {}
        })();
    """.trimIndent()
}
