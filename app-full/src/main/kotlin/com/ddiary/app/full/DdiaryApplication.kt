package com.ddiary.app.full

import android.app.Application
import com.ddiary.data.AndroidDatabaseFactory
import com.ddiary.data.SqlDelightGlucoseRepository
import com.ddiary.platform.logging.Logging
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDependencies
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers

class DdiaryApplication : Application() {
    private var components: LoggingComponents? = null
    private var manualGlucoseSlice: ManualGlucoseDependencies? = null

    val logging: LoggingComponents
        get() = requireNotNull(components) { "Logging components are created in onCreate" }

    val manualGlucose: ManualGlucoseDependencies
        get() = requireNotNull(manualGlucoseSlice) { "The manual glucose slice is created in onCreate" }

    override fun onCreate() {
        super.onCreate()
        // The :app-full composition root owns the system ports and the only logging wiring; the
        // adapter never builds them, so every wired slice reuses these instances (journal D105, ADR 0007).
        val logging = Logging.create(this, SystemClock(), UuidIdGenerator())
        components = logging
        // One SQLite driver and repository per process, so every screen action reaches the same
        // database (docs/architecture.md Section 6; ADR 0007).
        val database = AndroidDatabaseFactory(this).create()
        manualGlucoseSlice = manualGlucoseDependencies(
            repository = SqlDelightGlucoseRepository(database, Dispatchers.IO),
            logging = logging,
            localDateTimeConverter = SystemZoneLocalDateTimeConverter(ZoneId::systemDefault),
        )
    }
}
