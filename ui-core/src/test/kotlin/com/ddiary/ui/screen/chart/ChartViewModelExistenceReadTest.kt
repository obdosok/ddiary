package com.ddiary.ui.screen.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.settings.SettingsFakeRepository
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ChartViewModelExistenceReadTest {
    @Test
    fun withReadingsInTheWindowNeitherTheAllReadingsFlowNorExistenceReadIsSubscribed() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("a", now - HOUR_MS, 124.0)))
        }
        val viewModel = createViewModel(repository, FakeClock(now))
        advanceUntilIdle()

        assertEquals(0, repository.allReadingsSubscriptions)
        assertEquals(0, repository.existenceSubscriptions)
        assertNull(viewModel.state.value.emptyState)
    }

    @Test
    fun noReadingsAtAllShowsTheNoDataSourceEmptyState() = runChartTest {
        val repository = ChartFakeGlucoseRepository()
        val viewModel = createViewModel(repository, FakeClock(epochMs(2026, 12, 15, 16, 0)))
        advanceUntilIdle()

        assertEquals(ChartEmptyState.NO_DATA_SOURCE, viewModel.state.value.emptyState)
        assertEquals(0, repository.allReadingsSubscriptions)
        assertEquals(1, repository.existenceSubscriptions)
    }

    @Test
    fun anEmptyWindowWithOnlyOlderReadingsShowsTheNoReadingsInWindowState() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("older", now - 4 * DAY_MS, 120.0)))
        }
        val viewModel = createViewModel(repository, FakeClock(now))
        advanceUntilIdle()

        assertEquals(ChartEmptyState.NO_READINGS_IN_WINDOW, viewModel.state.value.emptyState)
        assertEquals(0, repository.allReadingsSubscriptions)
        assertEquals(1, repository.existenceSubscriptions)
    }

    @Test
    fun anEmptyWindowWithOnlyImplausibleOlderReadingsShowsTheNoDataSourceState() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(
                listOf(
                    reading(
                        "older-implausible",
                        now - 4 * DAY_MS,
                        600.0,
                        status = GlucosePlausibilityStatus.IMPLAUSIBLE,
                    ),
                ),
            )
        }
        val viewModel = createViewModel(repository, FakeClock(now))
        advanceUntilIdle()

        assertEquals(ChartEmptyState.NO_DATA_SOURCE, viewModel.state.value.emptyState)
        assertEquals(0, repository.allReadingsSubscriptions)
        assertEquals(1, repository.existenceSubscriptions)
    }

    @Test
    fun aStorageFailureOfTheExistenceReadIsLoggedOnceAndSetsTheLoadError() = runChartTest {
        val repository = ChartFakeGlucoseRepository().apply {
            existenceFailure = DomainError.Storage(IllegalStateException("existence read broken 124"))
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(repository, FakeClock(epochMs(2026, 12, 15, 16, 0)), logger)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
    }

    @Test
    fun anUnexpectedFailureOfTheExistenceReadIsLoggedOnceAndSetsTheLoadError() = runChartTest {
        val repository = ChartFakeGlucoseRepository().apply {
            existenceFailure = IllegalStateException("existence read boom 124")
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(repository, FakeClock(epochMs(2026, 12, 15, 16, 0)), logger)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
    }

    @Test
    fun aCancellationOfTheExistenceReadIsRethrownInsteadOfLogged() = runChartTest {
        val repository = ChartFakeGlucoseRepository().apply {
            existenceFailure = CancellationException("cancelled")
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(repository, FakeClock(epochMs(2026, 12, 15, 16, 0)), logger)
        advanceUntilIdle()

        assertTrue(logger.records.isEmpty())
        assertFalse(viewModel.state.value.loadError)
    }

    private fun createViewModel(
        repository: ChartFakeGlucoseRepository,
        clock: FakeClock,
        logger: FakeLogger = FakeLogger(),
    ): ChartViewModel = ChartViewModel(
        ChartDependencies(
            observeChartWindow = ObserveChartWindowUseCase(
                repository,
                FakeInsulinRepository(),
                ChartFakeMealRepository(),
            ),
            glucoseRepository = repository,
            observeDisplayUnit = ObserveDisplayUnitUseCase(SettingsFakeRepository()),
            observeActivityWindow = FakeChartActivityRepository().useCase(),
            idGenerator = FakeIdGenerator(),
            logger = logger,
            clock = clock,
            localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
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
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 3_600),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun runChartTest(block: suspend TestScope.() -> Unit) = runTest {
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
        const val DAY_MS = 24 * HOUR_MS
    }
}
