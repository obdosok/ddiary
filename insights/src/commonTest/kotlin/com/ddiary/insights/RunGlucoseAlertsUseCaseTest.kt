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
    private val meals = FakeMealRepository()
    private val store = FakeLevelBSettingsStore(TargetRange.DEFAULT)
    private val clock = FixedClock(alertMinute(0))
    private val useCase = RunGlucoseAlertsUseCase(
        repository,
        meals,
        ObserveTargetRangeUseCase(store),
        store::observeAlertSettings,
        clock,
    )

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
    fun unsetTargetRangeUsesTheDefaultRange() = runTest {
        store.emit(null)
        repository.emit(listOf(alertReading(0, 40.0)))

        assertEquals(listOf(AlertKind.LOW), useCase(flowOf(Unit)).toList().map { it.kind })
    }

    @Test
    fun readingUpToSixtySecondsAheadOfTheClockCounts() = runTest {
        repository.emit(listOf(alertReadingAt(alertMinute(0) + 59_000L, 60.0)))

        assertEquals(listOf(AlertKind.LOW), useCase(flowOf(Unit)).toList().map { it.kind })
    }

    @Test
    fun acknowledgeStopsTheFiveMinuteRepeat() = runTest {
        repository.emit(listOf(alertReading(0, 60.0)))
        val post = useCase(flowOf(Unit)).toList().single() as AlertCommand.Post
        useCase.acknowledge(AlertKind.LOW, post.postId)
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
            meals,
            ObserveTargetRangeUseCase(store),
            store::observeAlertSettings,
            clock,
        )

        assertFailsWith<IllegalStateException> { failing(flowOf(Unit)).toList() }
    }

    @Test
    fun storedSettingChangeAppliesAtTheNextTriggerAndKeepsTheEpisode() = runTest {
        repository.emit(listOf(alertReading(0, 60.0)))
        assertEquals(listOf(AlertKind.LOW), useCase(flowOf(Unit)).toList().map { it.kind })

        store.emitAlertSettings(AlertSettings(lowEnabled = false))
        clock.epochMs = alertMinute(5)
        val disabled = useCase(flowOf(Unit)).toList()
        assertEquals(listOf<AlertCommand>(AlertCommand.Clear(AlertKind.LOW)), disabled)

        store.emitAlertSettings(AlertSettings())
        clock.epochMs = alertMinute(10)
        assertEquals(listOf(AlertKind.LOW), useCase(flowOf(Unit)).toList().map { it.kind })
    }

    @Test
    fun carbMealOfTheWindowPausesTheLowAndMealsWithoutCarbsDoNot() = runTest {
        repository.emit(listOf(alertReading(0, 60.0)))
        meals.emit(listOf(alertMeal(alertMinute(0), 0.0), alertMeal(alertMinute(0), null)))
        assertEquals(listOf(AlertKind.LOW), useCase(flowOf(Unit)).toList().map { it.kind })

        meals.emit(listOf(alertMeal(alertMinute(0), 15.0)))
        clock.epochMs = alertMinute(5)
        assertEquals(listOf<AlertCommand>(AlertCommand.Clear(AlertKind.LOW)), useCase(flowOf(Unit)).toList())
    }
}
