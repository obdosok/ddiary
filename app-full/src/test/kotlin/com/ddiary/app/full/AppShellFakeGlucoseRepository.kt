package com.ddiary.app.full

import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal class AppShellFakeGlucoseRepository : GlucoseRepository {
    private val readings = MutableStateFlow(
        listOf(
            GlucoseReading(
                id = "reading-1",
                value = GlucoseValue.fromMgDl(124.0),
                status = GlucosePlausibilityStatus.OK,
                eventTime = EventTime(APP_SHELL_NOW_MS - 6 * APP_SHELL_HOUR_MS, 0),
                source = SourceId.MANUAL,
                externalId = null,
                updatedAtMs = APP_SHELL_NOW_MS,
            ),
        ),
    )

    override suspend fun save(reading: GlucoseReading) = Unit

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
        readings.map { list -> list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs } }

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

    override fun observeSearchReadings(
        source: SourceId,
        filter: HistorySearchFilter,
    ): Flow<List<GlucoseReading>> =
        if (!filter.matchGlucose) {
            flowOf(emptyList())
        } else {
            readings.map { list ->
                list.filter { it.source == source && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
            }
        }
}

private val APP_SHELL_NOW_MS: Long =
    LocalDateTime.of(2026, 12, 14, 15, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
private const val APP_SHELL_HOUR_MS: Long = 60 * 60 * 1_000
