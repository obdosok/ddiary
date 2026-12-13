package com.ddiary.app.store

import android.app.Application
import com.ddiary.platform.logging.Logging
import com.ddiary.platform.logging.LoggingComponents

class DdiaryApplication : Application() {
    private var components: LoggingComponents? = null

    val logging: LoggingComponents
        get() = requireNotNull(components) { "Logging components are created in onCreate" }

    override fun onCreate() {
        super.onCreate()
        // The :app-store composition root owns the system ports and the only logging wiring; the
        // adapter never builds them, so T11.8 reuses these instances (journal D105, ADR 0007).
        components = Logging.create(this, SystemClock(), UuidIdGenerator())
    }
}
