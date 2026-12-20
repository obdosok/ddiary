package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class RunGlucoseAlertsUseCaseTest {
    private val repository = FakeGlucoseRepository()
    private val store = FakeLevelBSettingsStore(TargetRange.DEFAULT)
    private val clock = FixedClock(alertMinute(0))
    private val useCase = RunGlucoseAlertsUseCase(repository, store, clock)

    @Test
    fun triggerReadsRecentReadingsAndEmitsAPost() = runTest {
        repository.emit(listOf(alertReading(0, 60.0)))

        val commands = useCase(flowOf(Unit)).toList()

        assertEquals(listOf(AlertKind.LOW), commands.map { it.kind })
    }

    @Test
    fun implausibleReadingNeverTriggers() = runTest {
        repository.emit(listOf(alertReading(0, 5.0, GlucosePlausibilityStatus.IMPLAUSIBLE)))

        assertTrue(useCase(flowOf(Unit)).toList().isEmpty())
    }

    @Test
    fun unsetTargetRangeGivesNoThresholdAlert() = runTest {
        store.emit(null)
        repository.emit(listOf(alertReading(0, 40.0)))

        assertTrue(useCase(flowOf(Unit)).toList().isEmpty())
    }

    @Test
    fun acknowledgeStopsTheFiveMinuteRepeat() = runTest {
        repository.emit(listOf(alertReading(0, 60.0)))
        useCase(flowOf(Unit)).toList()
        useCase.acknowledge(AlertKind.LOW)
        clock.epochMs = alertMinute(6)

        assertTrue(useCase(flowOf(Unit)).toList().isEmpty())
    }

    @Test
    fun noDataTickPostsWithoutANewReading() = runTest {
        repository.emit(listOf(alertReading(0, 100.0)))
        clock.epochMs = alertMinute(25)

        assertEquals(listOf(AlertKind.NO_DATA), useCase(flowOf(Unit)).toList().map { it.kind })
    }

    @Test
    fun repositoryFailurePropagates() = runTest {
        val failing = RunGlucoseAlertsUseCase(
            object : com.ddiary.diary.GlucoseRepository by repository {
                override fun observeLatestReading() = error("boom")
            },
            store,
            clock,
        )

        assertFailsWith<IllegalStateException> { failing(flowOf(Unit)).toList() }
    }
}
