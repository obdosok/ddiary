package com.ddiary.insights

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SilenceAlertsUseCaseTest {
    private val store = FakeLevelBSettingsStore()
    private val clock = FixedClock(5_000_000L)
    private val useCase = SilenceAlertsUseCase(store, clock)

    @Test
    fun silencesUntilNowPlusMinutesKeepingOtherSettings() = runTest {
        store.emitAlertSettings(AlertSettings(highEnabled = true, vibrationOnly = true))

        assertTrue(useCase.silenceFor(360))

        val saved = store.observeAlertSettings().first()
        assertEquals(5_000_000L + 360 * MINUTE_MS, saved.silencedUntilUtcMs)
        assertTrue(saved.highEnabled)
        assertTrue(saved.vibrationOnly)
    }

    @Test
    fun rejectsMoreThanSixHoursAndLessThanOneMinute() = runTest {
        assertFalse(useCase.silenceFor(361))
        assertFalse(useCase.silenceFor(0))
        assertFalse(useCase.silenceFor(-5))

        assertNull(store.observeAlertSettings().first().silencedUntilUtcMs)
    }

    @Test
    fun endSilenceClearsIt() = runTest {
        useCase.silenceFor(60)
        useCase.endSilence()

        assertNull(store.observeAlertSettings().first().silencedUntilUtcMs)
    }
}
