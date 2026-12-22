package com.ddiary.ui.full.settings

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.insights.AlertSettings
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.ObserveTargetRangeUseCase
import com.ddiary.insights.TargetRange
import com.ddiary.insights.UpdateTargetRangeUseCase
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeLevelBSettingsStore(initial: TargetRange? = null) : LevelBSettingsStore {
    val saved = mutableListOf<TargetRange>()
    var failure: Throwable? = null
    var saveGate: CompletableDeferred<Unit>? = null
    var attempts = 0
    private val range = MutableStateFlow(initial)
    private val period = MutableStateFlow<AnalyticsPeriod?>(null)

    override fun observeTargetRange(): Flow<TargetRange?> = range

    override suspend fun saveTargetRange(range: TargetRange) {
        attempts += 1
        saveGate?.await()
        failure?.let { throw it }
        saved += range
        this.range.value = range
    }

    override fun observeAnalyticsPeriod(): Flow<AnalyticsPeriod?> = period

    override suspend fun saveAnalyticsPeriod(period: AnalyticsPeriod) {
        this.period.value = period
    }

    val savedAlerts = mutableListOf<AlertSettings>()
    var alertFailure: Throwable? = null
    private val alertSettings = MutableStateFlow(AlertSettings())

    override fun observeAlertSettings(): Flow<AlertSettings> = alertSettings

    override suspend fun saveAlertSettings(settings: AlertSettings) {
        alertFailure?.let { throw it }
        savedAlerts += settings
        alertSettings.value = settings
    }

    fun emitAlerts(settings: AlertSettings) {
        alertSettings.value = settings
    }

    fun emit(range: TargetRange?) {
        this.range.value = range
    }

    private val dextroseGrams = MutableStateFlow<Double?>(null)

    override fun observeDextroseTabletGrams(): Flow<Double?> = dextroseGrams

    override suspend fun saveDextroseTabletGrams(grams: Double) {
        dextroseGrams.value = grams
    }
}

internal class FixedClock(private val epochMs: Long) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal class SequentialIdGenerator : IdGenerator {
    val issued = mutableListOf<String>()

    override fun nextId(): String {
        val id = "00000000-0000-4000-8000-" + (issued.size + 1).toString().padStart(12, '0')
        issued += id
        return id
    }
}

internal class RecordingLogger : Logger {
    val records = mutableListOf<LogRecord>()
    var throwOnLog: Throwable? = null

    override fun log(record: LogRecord) {
        throwOnLog?.let { throw it }
        records += record
    }
}

internal class TargetRangeHarness(
    initial: TargetRange? = null,
    locale: Locale = Locale.ENGLISH,
) {
    val store = FakeLevelBSettingsStore(initial)
    val clock = FixedClock(1_700_000_000_000L)
    val logger = RecordingLogger()
    val idGenerator = SequentialIdGenerator()
    val formatter = GlucoseFormatter(locale, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))
    private val observe = ObserveTargetRangeUseCase(store)
    private val update = UpdateTargetRangeUseCase(store, clock, logger)

    fun viewModel(): TargetRangeViewModel = TargetRangeViewModel(
        observeTargetRange = observe,
        updateTargetRange = update,
        idGenerator = idGenerator,
        formatter = formatter,
    )
}
