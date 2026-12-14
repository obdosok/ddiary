package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.domain.insulin.InsulinCatalogEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

internal class FakeGlucoseRepository : GlucoseRepository {
    val saved = mutableListOf<GlucoseReading>()
    var failure: Throwable? = null
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())
    private val auditReadings = MutableStateFlow<List<GlucoseReading>>(emptyList())

    override suspend fun save(reading: GlucoseReading) {
        failure?.let { throw it }
        saved += reading
        readings.value = saved.toList()
        auditReadings.value = saved.toList()
    }

    override fun observeReadings(): Flow<List<GlucoseReading>> = readings.asStateFlow()

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = auditReadings.asStateFlow()
}

internal class FixedGlucoseRepository(
    private val readings: List<GlucoseReading>,
    private val auditReadings: List<GlucoseReading> = readings,
) : GlucoseRepository {
    override suspend fun save(reading: GlucoseReading) = Unit

    override fun observeReadings(): Flow<List<GlucoseReading>> = flowOf(readings)

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = flowOf(auditReadings)
}

internal class FixedInsulinCatalogRepository(
    private val entries: List<InsulinCatalogEntry>,
) : InsulinCatalogRepository {
    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> = flowOf(entries)
}

internal class FakeClock(var epochMs: Long, var offsetSeconds: Int = 0) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = offsetSeconds
}

internal class SequentialIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "id-${++issued}"
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}
