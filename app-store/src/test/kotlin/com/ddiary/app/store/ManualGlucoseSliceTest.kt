package com.ddiary.app.store

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseInput
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.platform.logging.LoggingComponents
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ManualGlucoseSliceTest {
    @Test
    fun reusesTheProcessLoggingComponents() {
        val logging = testLogging()

        val dependencies = manualGlucoseDependencies(
            repository = RecordingGlucoseRepository(),
            logging = logging,
            localDateTimeConverter = warsawConverter(),
        )

        assertSame(logging.clock, dependencies.clock)
        assertSame(logging.idGenerator, dependencies.idGenerator)
        assertSame(logging.logger, dependencies.logger)
    }

    @Test
    fun convertsEditedTimesInTheInjectedZone() {
        val dependencies = manualGlucoseDependencies(
            repository = RecordingGlucoseRepository(),
            logging = testLogging(),
            localDateTimeConverter = warsawConverter(),
        )

        val eventTime = dependencies.localDateTimeConverter.toEventTime(
            LocalDateTime.of(2026, 1, 15, 12, 0),
        )

        assertEquals(3_600, eventTime.utcOffsetSeconds)
    }

    @Test
    fun writesAndObservesThroughOneRepository() = runBlocking {
        val repository = RecordingGlucoseRepository()
        val logging = testLogging()
        val dependencies = manualGlucoseDependencies(repository, logging, warsawConverter())

        val reading = dependencies.entryService.record(
            GlucoseInput(
                mgDl = 124.0,
                eventTime = EventTime(utcEpochMs = 1_000L, utcOffsetSeconds = 3_600),
                source = SourceId.MANUAL,
            ),
            TraceId("save-1"),
        )

        assertEquals("id-1", reading.id)
        assertEquals(1_000L, reading.updatedAtMs)
        assertEquals("id-2", logging.idGenerator.nextId())
        assertEquals(listOf(reading), repository.saved)
        assertEquals(listOf(reading), dependencies.observeReadings().first())
    }

    @Test
    fun logsStorageFailuresThroughTheProcessLogger() = runBlocking {
        val repository = RecordingGlucoseRepository().apply { failure = IllegalStateException("disk full") }
        val logger = RecordingLogger()
        val dependencies = manualGlucoseDependencies(repository, testLogging(logger), warsawConverter())

        val failure = runCatching {
            dependencies.entryService.record(
                GlucoseInput(
                    mgDl = 124.0,
                    eventTime = EventTime(utcEpochMs = 1_000L, utcOffsetSeconds = 3_600),
                    source = SourceId.MANUAL,
                ),
                TraceId("save-1"),
            )
        }.exceptionOrNull()

        assertTrue(failure is DomainError.Storage)
        val record = logger.records.single()
        assertEquals(LogEventCode("diary.glucose_write_failed"), record.eventCode)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(TraceId("save-1"), record.traceId)
    }

    private fun testLogging(logger: Logger = SilentLogger()): LoggingComponents = LoggingComponents(
        logger = logger,
        clock = FixedClock(),
        idGenerator = SequentialIdGenerator(),
    )

    private fun warsawConverter(): SystemZoneLocalDateTimeConverter =
        SystemZoneLocalDateTimeConverter { WARSAW }

    private companion object {
        val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
    }
}

private class RecordingGlucoseRepository : GlucoseRepository {
    val saved = mutableListOf<GlucoseReading>()
    var failure: Throwable? = null
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())

    override suspend fun save(reading: GlucoseReading) {
        failure?.let { throw it }
        saved += reading
        readings.value = saved.toList()
    }

    override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult =
        GlucoseImportWriteResult(written = 0, ignored = 0)

    override suspend fun findActiveById(id: String): GlucoseReading? = null

    override suspend fun update(reading: GlucoseReading) = Unit

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

    override suspend fun restore(id: String): Boolean = false

    override suspend fun readAutomaticSamplesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): List<GlucoseSample> = readings.value
        .filter {
            it.source != SourceId.MANUAL &&
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                it.eventTime.utcEpochMs < toUtcEpochMs
        }
        .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        .map { GlucoseSample(it.eventTime.utcEpochMs, it.eventTime.utcOffsetSeconds, it.value.mgDl, it.status) }

    override fun observeReadings(): Flow<List<GlucoseReading>> = readings

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = readings

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        readings.map { list ->
            list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs }
        }

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        readings.map { list ->
            list.filter {
                it.source == SourceId.MANUAL &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs
            }.sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeReadingsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<GlucoseReading>> =
        readings.map { list ->
            list.filter {
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                    it.eventTime.utcEpochMs < toUtcEpochMs
            }
        }

    override fun observeLatestReading(): Flow<GlucoseReading?> =
        readings.map { list ->
            list.filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
                .maxWithOrNull(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> =
        readings.map { list ->
            list.filter {
                it.source == SourceId.MANUAL && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE
            }
                .sortedWith(
                    compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                )
                .take(limit.toInt())
        }

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> =
        readings.map { list ->
            list.any {
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    (source == null || it.source == source) &&
                    it.eventTime.utcEpochMs < utcEpochMs
            }
        }

    override fun observeSearchReadings(source: SourceId, filter: HistorySearchFilter): Flow<List<GlucoseReading>> =
        flowOf(emptyList())
}

private class SilentLogger : Logger {
    override fun log(record: LogRecord) = Unit
}

private class RecordingLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}

private class FixedClock : Clock {
    override fun nowUtcEpochMs(): Long = 1_000L

    override fun currentUtcOffsetSeconds(): Int = 0
}

private class SequentialIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "id-${++issued}"
}
