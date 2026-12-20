package com.letter.zeropwa

import com.letter.zeropwa.keepalive.PwaBackgroundScripts
import org.junit.Assert.assertTrue
import org.junit.Test

class PwaBackgroundScriptsTest {

    @Test
    fun bootstrapInstallsWebSocketHookAndNotificationShim() {
        val script = PwaBackgroundScripts.PAGE_BOOTSTRAP_JS
        assertTrue(script.contains("__zeropwa_ws_hooked"))
        assertTrue(script.contains("__zeropwa_active_websockets"))
        assertTrue(script.contains("__zeroPwaNotificationBridge"))
        assertTrue(script.contains("__zeroPwaResolveNotificationPermission"))
        assertTrue(script.contains("requestPermission"))
        assertTrue(script.contains("Object.defineProperty(window, 'Notification'"))
        assertTrue(script.contains("bridge.show"))
        assertTrue(script.contains("bridge.close"))
        // 两个脚本都只作用于顶层文档，避免在 iframe 内重复安装追踪
        assertTrue(script.contains("if (window.top !== window) return;"))
    }

    @Test
    fun reconnectPulseTargetsTrackedSockets() {
        val script = PwaBackgroundScripts.RECONNECT_PULSE_JS
        assertTrue(script.contains("window.__zeropwa_active_websockets"))
        assertTrue(script.contains("visibilitychange"))
        assertTrue(script.contains("ws.readyState"))
        assertTrue(script.contains("ws.send('')"))
    }
}
