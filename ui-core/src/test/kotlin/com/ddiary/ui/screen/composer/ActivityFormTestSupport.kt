package com.ddiary.ui.screen.composer

import com.ddiary.diary.ActivityEntryService
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivityType
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

internal val ACTIVITY_NOW_MS = epochMs(2026, 12, 14, 12, 30)
internal const val MINUTE_MS = 60_000L

internal fun activityClock() = FakeClock(ACTIVITY_NOW_MS)

internal fun activitySession(
    id: String = "a1",
    source: SourceId = SourceId.MANUAL,
    durationMinutes: Int = 45,
    intensity: ActivityIntensity? = ActivityIntensity.MODERATE,
    note: String? = "park",
): ActivitySession {
    val start = ACTIVITY_NOW_MS - 90 * MINUTE_MS
    return ActivitySession(
        id = id,
        start = EventTime(start, utcOffsetSeconds = 0),
        endUtcMs = start + durationMinutes * MINUTE_MS,
        type = ActivityType.CYCLING,
        intensity = intensity,
        note = note,
        source = source,
        externalId = if (source == SourceId.MANUAL) null else "ext-$id",
    )
}

internal fun ComposerViewModel.openActivityTab(): ComposerViewModel {
    onOpened()
    onTabSelected(ComposerTab.ACTIVITY)
    return this
}

internal val ComposerViewModel.activityState: ActivityFormUiState get() = state.value.activity

internal val ComposerViewModel.startMs: Long get() = state.value.time.selected.utcEpochMs

@OptIn(ExperimentalCoroutinesApi::class)
internal fun runActivityTest(block: suspend TestScope.() -> Unit) = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
        block()
    } finally {
        // The view model's catalog and default-insulin reads run on Main; let them finish first.
        advanceUntilIdle()
        Dispatchers.resetMain()
    }
}

internal fun activityPorts(
    repository: FakeComposerActivityRepository,
    clock: FakeClock,
    idGenerator: FakeIdGenerator,
    logger: FakeLogger,
) = ComposerActivityPorts(ActivityEntryService(repository, clock, idGenerator, logger), repository)

internal fun createActivityViewModel(
    repository: FakeComposerActivityRepository = FakeComposerActivityRepository(),
    logger: FakeLogger = FakeLogger(),
): ComposerViewModel = createComposerViewModel(
    clock = activityClock(),
    insulin = InsulinFakes().also { it.activity = repository },
    logger = logger,
)
