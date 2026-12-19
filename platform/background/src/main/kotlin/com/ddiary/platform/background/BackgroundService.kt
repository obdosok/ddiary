package com.ddiary.platform.background

import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Declared by each app's manifest, not by this library (ADR 0009 Decision 2). */
class BackgroundService : Service() {
    private var runtime: BackgroundRuntime? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val current = runtime ?: createRuntime().also { runtime = it }
        current.start()
        return START_STICKY
    }

    override fun onDestroy() {
        runtime?.stop()
        runtime = null
        super.onDestroy()
    }

    private fun createRuntime(): BackgroundRuntime {
        val setup = Background.requireSetup()
        val notifications = OngoingNotifications(this, setup.channelName)
        notifications.ensureChannel()
        val host = ForegroundHost { typeMask, content ->
            ServiceCompat.startForeground(
                this,
                OngoingNotifications.NOTIFICATION_ID,
                notifications.build(content),
                typeMask,
            )
        }
        return BackgroundRuntime(
            setup = setup,
            host = host,
            scheduler = Background.tickScheduler(this, setup),
            failures = FailureLogger(setup.logger, setup.clock, setup.ids),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
}
