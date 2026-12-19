package com.ddiary.calibration

import com.ddiary.dataf.CalibrationCheck
import com.ddiary.dataf.CalibrationCheckRepository
import com.ddiary.diary.GlucoseHistoryReadRepository
import com.ddiary.diary.GlucoseReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

internal class FakeCheckRepository : CalibrationCheckRepository {
    private val state = MutableStateFlow<Map<String, CalibrationCheck>>(emptyMap())
    var failure: Throwable? = null
    var upserts = 0

    /** Runs once just before the next write, as a user's action landing between a pass's read and write. */
    var beforeNextWrite: (() -> Unit)? = null

    val rows: List<CalibrationCheck> get() = state.value.values.sortedBy { it.checkedAtMs }

    fun row(recordId: String): CalibrationCheck? = state.value[recordId]

    override suspend fun upsert(check: CalibrationCheck) {
        failure?.let { throw it }
        runHook()
        upserts++
        state.value = state.value + (check.glucoseRecordId to check)
    }

    override suspend fun upsertKeepingExclusion(check: CalibrationCheck) {
        failure?.let { throw it }
        runHook()
        upserts++
        val kept = state.value[check.glucoseRecordId]?.excluded ?: check.excluded
        state.value = state.value + (check.glucoseRecordId to check.copy(excluded = kept))
    }

    fun markExcluded(glucoseRecordId: String) {
        state.value = state.value + (glucoseRecordId to state.value.getValue(glucoseRecordId).copy(excluded = true))
    }

    private fun runHook() {
        beforeNextWrite?.let {
            beforeNextWrite = null
            it()
        }
    }

    override suspend fun setExcluded(glucoseRecordId: String, excluded: Boolean) {
        val row = state.value.getValue(glucoseRecordId)
        state.value = state.value + (glucoseRecordId to row.copy(excluded = excluded))
    }

    override fun observeSession(sessionId: String): Flow<List<CalibrationCheck>> = state.map { rows ->
        rows.values.filter { it.sessionId == sessionId }.sortedBy { it.checkedAtMs }
    }

    override suspend fun deleteByRecord(glucoseRecordId: String) {
        failure?.let { throw it }
        state.value = state.value - glucoseRecordId
    }
}

internal class FakeFingersticks : GlucoseHistoryReadRepository {
    private val state = MutableStateFlow<List<GlucoseReading>>(emptyList())
    var failure: Throwable? = null

    fun put(reading: GlucoseReading) {
        state.value = state.value.filter { it.id != reading.id } + reading
    }

    fun remove(id: String) {
        state.value = state.value.filter { it.id != id }
    }

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> = flow {
        failure?.let { throw it }
        state.map { list ->
            list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs }.sortedBy { it.eventTime.utcEpochMs }
        }
            .collect { emit(it) }
    }
}

internal class FakeSetting(initial: Boolean = true) : CalibrationSetting {
    val enabled = MutableStateFlow(initial)

    override fun observeEnabled(): Flow<Boolean> = enabled
}
