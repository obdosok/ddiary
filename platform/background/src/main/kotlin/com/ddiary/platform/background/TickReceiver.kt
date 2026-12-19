package com.ddiary.platform.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Declared `exported="false"` by each app's manifest (ADR 0009 Decision 3). */
class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val runner = Background.tickRunner(context) ?: return
        val pending = goAsync()
        // UNDISPATCHED takes the wake lock on this thread before the receiver returns.
        CoroutineScope(Dispatchers.Default).launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                runner.runTick()
            } finally {
                pending.finish()
            }
        }
    }
}
