package com.ddiary.app.store

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.GlucoseInput
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.platform.logging.LoggingComponents
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ManualGlucoseSliceTest {
    @Test
    fun reusesTheProcessLoggingComponents() {
        val logging = testLogging()

        val dependencies = manualGlucoseDependencies(
            repository = RecordingGlucoseRepository(),
            logging = logging,
            zoneId = WARSAW,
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
            zoneId = WARSAW,
        )

        val eventTime = dependencies.localDateTimeConverter.toEventTime(
            LocalDateTime.of(2026, 1, 15, 12, 0),
        )

        assertEquals(3_600, eventTime.utcOffsetSeconds)
    }

    @Test
    fun writesAndObservesThroughOneRepository() = runBlocking {
        val repository = RecordingGlucoseRepository()
        val dependencies = manualGlucoseDependencies(repository, testLogging(), WARSAW)

        val reading = dependencies.entryService.record(
            GlucoseInput(
                mgDl = 124.0,
                eventTime = EventTime(utcEpochMs = 1_000L, utcOffsetSeconds = 3_600),
                source = SourceId.MANUAL,
            ),
            TraceId("save-1"),
        )

        assertEquals(listOf(reading), repository.saved)
        assertEquals(listOf(reading), dependencies.observeReadings().first())
    }

    private fun testLogging(): LoggingComponents = LoggingComponents(
        logger = SilentLogger(),
        clock = FixedClock(),
        idGenerator = SequentialIdGenerator(),
    )

    private companion object {
        val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
    }
}

private class RecordingGlucoseRepository : GlucoseRepository {
    val saved = mutableListOf<GlucoseReading>()
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())

    override suspend fun save(reading: GlucoseReading) {
        saved += reading
        readings.value = saved.toList()
    }

    override fun observeReadings(): Flow<List<GlucoseReading>> = readings

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = readings
}

private class SilentLogger : Logger {
    override fun log(record: LogRecord) = Unit
}

private class FixedClock : Clock {
    override fun nowUtcEpochMs(): Long = 1_000L

    override fun currentUtcOffsetSeconds(): Int = 0
}

private class SequentialIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "id-${++issued}"
}
