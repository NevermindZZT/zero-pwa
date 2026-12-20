package com.letter.zeropwa.keepalive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PwaKeepAliveStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == PwaKeepAliveService.ACTION_STOP_ALL) {
            PwaKeepAliveCoordinator.stopAllAndDisable(context)
        }
    }
}
