package com.ddiary.ui.screen.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

internal class ChartFakeGlucoseRepository : GlucoseRepository by FakeGlucoseRepository() {
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())
    var windowFlow: ((Long) -> Flow<List<GlucoseReading>>)? = null
    var windowFailure: Throwable? = null
    var readingsFailure: Throwable? = null
    var allReadingsSubscriptions = 0
        private set

    override fun observeReadings(): Flow<List<GlucoseReading>> = flow {
        allReadingsSubscriptions += 1
        readingsFailure?.let { failure -> throw failure }
        emitAll(readings)
    }

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        windowFlow?.invoke(fromUtcEpochMs)
            ?: windowFailure?.let { failure -> flow { throw failure } }
            ?: readings.map { list -> list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs } }

    fun emit(list: List<GlucoseReading>) {
        readings.value = list
    }
}
