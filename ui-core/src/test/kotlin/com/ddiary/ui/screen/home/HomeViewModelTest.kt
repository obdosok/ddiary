package com.ddiary.ui.screen.home

import com.ddiary.common.Severity
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @Test
    fun noReadingShowsTheEmptyStateAfterTheFirstEmission() = runHomeTest {
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(epochMs(2026, 12, 14, 12, 30)))
        advanceUntilIdle()
        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.latestReading)
        assertTrue(state.latestRecords.isEmpty())
        assertFalse(state.loadError)
    }

    @Test
    fun aFreshReadingShowsItsValueUnitAgeAndLatestRecord() = runHomeTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("a", epochMs(2026, 12, 14, 12, 30), 124.0)))
        val viewModel = createViewModel(repository, clock)
        advanceUntilIdle()
        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertFalse(state.loadError)
        val latest = assertNotNull(state.latestReading)
        assertEquals("124", latest.valueText)
        assertEquals("mg/dL", latest.unitText)
        assertEquals(HomeAge.Minutes(0), latest.age)
        assertFalse(latest.isOutOfRange)
        val row = state.latestRecords.single()
        assertEquals("a", row.id)
        assertEquals("124", row.valueText)
        assertEquals("mg/dL", row.unitText)
        val expectedTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(Locale.ENGLISH)
            .format(LocalDateTime.of(2026, 12, 14, 14, 30))
        assertEquals(expectedTime, row.eventTimeText)
        assertFalse(row.isOutOfRange)
    }

    @Test
    fun ageTextMovesWithTheClockAndSplitsHoursAndMinutes() = runHomeTest {
        val readingTime = epochMs(2026, 12, 14, 12, 0)
        val clock = FakeClock(readingTime + 25 * MINUTE_MS)
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("a", readingTime, 124.0)))
        val viewModel = createViewModel(repository, clock)
        advanceUntilIdle()
        assertEquals(HomeAge.Minutes(25), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs += MINUTE_MS
        viewModel.onMinuteTick()
        assertEquals(HomeAge.Minutes(26), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs = readingTime + 2 * HOUR_MS
        viewModel.onMinuteTick()
        assertEquals(HomeAge.Hours(2), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs = readingTime + 2 * HOUR_MS + 5 * MINUTE_MS
        viewModel.onMinuteTick()
        assertEquals(HomeAge.HoursMinutes(2, 5), assertNotNull(viewModel.state.value.latestReading).age)
    }

    @Test
    fun showsOnlyTheThreeLatestManualRecordsNewestFirst() = runHomeTest {
        val base = epochMs(2026, 12, 14, 9, 0)
        val repository = FakeGlucoseRepository()
        repository.emit(
            listOf(
                reading("old", base, 100.0),
                reading("newest", base + 3 * HOUR_MS, 150.0, GlucosePlausibilityStatus.OUT_OF_RANGE),
                reading("middle", base + 2 * HOUR_MS, 120.0),
                reading("second", base + HOUR_MS, 110.0),
                GlucoseReading(
                    id = "cgm",
                    value = GlucoseValue.fromMgDl(130.0),
                    status = GlucosePlausibilityStatus.OK,
                    eventTime = EventTime(base + 4 * HOUR_MS, utcOffsetSeconds = 7_200),
                    source = SourceId.CGM_DIRECT,
                    externalId = null,
                    updatedAtMs = 0L,
                ),
            ),
        )
        val viewModel = createViewModel(repository, FakeClock(base + 5 * HOUR_MS))
        advanceUntilIdle()
        val state = viewModel.state.value
        assertEquals(listOf("newest", "middle", "second"), state.latestRecords.map { it.id })
        assertTrue(assertNotNull(state.latestReading).isOutOfRange)
        assertTrue(state.latestRecords.first().isOutOfRange)
        assertEquals("150", state.latestReading?.valueText)
    }

    @Test
    fun aLoadFailureIsLoggedPerAttemptWithItsOwnTraceIdAndRetryRecovers() = runHomeTest {
        val repository = FakeGlucoseRepository()
        repository.observationFailure = IllegalStateException("disk broken 124 mg/dL")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository, FakeClock(epochMs(2026, 12, 14, 12, 30)), logger, idGenerator)
        advanceUntilIdle()
        assertEquals(true, viewModel.state.value.loadError)
        val first = logger.records.single()
        assertEquals("ui.home_load_failed", first.eventCode.value)
        assertEquals(Severity.ERROR, first.severity)
        assertEquals(idGenerator.issued[0], first.traceId.value)
        val error = assertNotNull(first.error)
        assertFalse(error.stackTrace.contains("124"))
        assertFalse(error.stackTrace.contains("disk broken"))

        repository.observationFailure = null
        repository.emit(listOf(reading("a", epochMs(2026, 12, 14, 12, 30), 124.0)))
        viewModel.onRetryLoad()
        advanceUntilIdle()
        val retried = viewModel.state.value
        assertFalse(retried.loadError)
        assertNotNull(retried.latestReading)
        assertEquals(1, logger.records.size)
        assertNotEquals(idGenerator.issued[0], idGenerator.issued[1])
    }

    @Test
    fun aRetryFailureLogsANewTraceId() = runHomeTest {
        val repository = FakeGlucoseRepository()
        repository.observationFailure = IllegalStateException("read failed")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository, FakeClock(epochMs(2026, 12, 14, 12, 30)), logger, idGenerator)
        advanceUntilIdle()
        viewModel.onRetryLoad()
        advanceUntilIdle()
        assertEquals(2, logger.records.size)
        assertEquals(idGenerator.issued[0], logger.records[0].traceId.value)
        assertEquals(idGenerator.issued[1], logger.records[1].traceId.value)
        assertNotEquals(logger.records[0].traceId, logger.records[1].traceId)
        assertTrue(viewModel.state.value.loadError)
    }

    private fun createViewModel(
        repository: FakeGlucoseRepository,
        clock: FakeClock,
        logger: FakeLogger = FakeLogger(),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
    ): HomeViewModel = HomeViewModel(
        observeReadings = ObserveGlucoseReadingsUseCase(repository),
        idGenerator = idGenerator,
        logger = logger,
        time = ManualGlucoseTime(clock, DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC)),
        display = ManualGlucoseDisplay(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        ),
    )

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 7_200),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun runHomeTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
