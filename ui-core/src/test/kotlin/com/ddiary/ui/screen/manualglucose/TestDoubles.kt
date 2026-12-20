package com.ddiary.ui.screen.manualglucose

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal class FakeClock(var epochMs: Long, var offsetSeconds: Int = 0) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = offsetSeconds
}

internal class FakeIdGenerator(
    private val failureOnCall: Int? = null,
    private val failureMessage: String = "id generator failed",
) : IdGenerator {
    val issued = mutableListOf<String>()
    private var calls = 0
    override fun nextId(): String {
        calls += 1
        if (calls == failureOnCall) error(failureMessage)
        val id = "00000000-0000-4000-8000-" + calls.toString().padStart(12, '0')
        issued += id
        return id
    }
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()
    var failNextLogWith: Throwable? = null

    override fun log(record: LogRecord) {
        failNextLogWith?.let { failure ->
            failNextLogWith = null
            throw failure
        }
        records += record
    }
}

internal class FakeGlucoseRepository : GlucoseRepository {
    val saved = mutableListOf<GlucoseReading>()
    val updated = mutableListOf<GlucoseReading>()
    val softDeleted = mutableListOf<String>()
    val restored = mutableListOf<String>()
    var saveFailure: Throwable? = null
    var saveGate: CompletableDeferred<Unit>? = null
    var updateGate: CompletableDeferred<Unit>? = null
    var softDeleteGate: CompletableDeferred<Unit>? = null
    var restoreGate: CompletableDeferred<Unit>? = null
    var observationFailure: Throwable? = null
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())

    override suspend fun save(reading: GlucoseReading) {
        saveGate?.await()
        saveFailure?.let { throw it }
        saved += reading
        readings.update { it + reading }
    }

    override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult =
        GlucoseImportWriteResult(written = 0, ignored = 0)

    override suspend fun findActiveById(id: String): GlucoseReading? =
        if (id in deletedIds.value) null else activeReading(id)

    private fun activeReading(id: String): GlucoseReading? =
        (readings.value + updated).lastOrNull { it.id == id }

    override suspend fun update(reading: GlucoseReading) {
        updateGate?.await()
        saveFailure?.let { throw it }
        updated += reading
        readings.update { list -> list.map { if (it.id == reading.id) reading else it } }
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        softDeleteGate?.await()
        saveFailure?.let { throw it }
        if (id in deletedIds.value || activeReading(id) == null) return false
        deletedIds.update { it + id }
        softDeleted += id
        return true
    }

    override suspend fun restore(id: String): Boolean {
        restoreGate?.await()
        saveFailure?.let { throw it }
        if (id !in deletedIds.value) return false
        deletedIds.update { it - id }
        restored += id
        return true
    }

    override suspend fun readAutomaticSamplesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): List<GlucoseSample> = readings.value
        .filter {
            it.id !in deletedIds.value &&
                it.source != SourceId.MANUAL &&
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                it.eventTime.utcEpochMs < toUtcEpochMs
        }
        .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        .map { GlucoseSample(it.eventTime.utcEpochMs, it.eventTime.utcOffsetSeconds, it.value.mgDl, it.status) }

    override fun observeReadings(): Flow<List<GlucoseReading>> =
        observationFailure?.let { failure -> flow<List<GlucoseReading>> { throw failure } }
            ?: combine(readings, deletedIds) { list, deleted -> list.filterNot { it.id in deleted } }

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = readings.asStateFlow()

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted ->
            list.filter { it.id !in deleted && it.eventTime.utcEpochMs >= fromUtcEpochMs }
        }

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted ->
            list.filter {
                it.id !in deleted &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.source == SourceId.MANUAL &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs
            }.sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeReadingsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted ->
            list.filter {
                it.id !in deleted &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                    it.eventTime.utcEpochMs < toUtcEpochMs
            }
        }

    override fun observeLatestReading(): Flow<GlucoseReading?> =
        observationFailure?.let { failure -> flow<GlucoseReading?> { throw failure } }
            ?: combine(readings, deletedIds) { list, deleted ->
                list.filter {
                    it.id !in deleted && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE
                }.maxWithOrNull(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> =
        observationFailure?.let { failure -> flow<List<GlucoseReading>> { throw failure } }
            ?: combine(readings, deletedIds) { list, deleted ->
                list.filter {
                    it.id !in deleted &&
                        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                        it.source == SourceId.MANUAL
                }
                    .sortedWith(
                        compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }
                            .thenByDescending { it.id },
                    )
                    .take(limit.toInt())
            }

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> =
        observationFailure?.let { failure -> flow<Boolean> { throw failure } }
            ?: combine(readings, deletedIds) { list, deleted ->
                list.any {
                    it.id !in deleted &&
                        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                        (source == null || it.source == source) &&
                        it.eventTime.utcEpochMs < utcEpochMs
                }
            }

    override fun observeSearchReadings(source: SourceId, filter: HistorySearchFilter): Flow<List<GlucoseReading>> =
        flowOf(emptyList())

    fun emit(readingsToEmit: List<GlucoseReading>) {
        readings.value = readingsToEmit
    }
}
