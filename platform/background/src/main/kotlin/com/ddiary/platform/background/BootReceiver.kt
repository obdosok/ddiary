package com.ddiary.platform.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Declared `exported="false"` with `BOOT_COMPLETED` by each app's manifest (ADR 0009 Decision 4). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val setup = Background.installedSetup()
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && setup != null && setup.isEnabled()) {
            FailureLogger(setup.logger, setup.clock, setup.ids)
                .guard(FailureLogger.BOOT_START_FAILED) { Background.start(context) }
        }
    }
}
