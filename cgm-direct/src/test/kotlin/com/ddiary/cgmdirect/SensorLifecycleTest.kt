package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SensorLifecycleTest {
    private val libre2Lifetime = 14 * 24 * 60
    private val libre2PlusLifetime = 15 * 24 * 60

    private fun lifecycle(state: SensorState, age: Int, family: SensorFamily = SensorFamily.Libre2) =
        SensorLifecycle.from(state, age, family)

    @Test
    fun notStartedFromFram() {
        assertEquals(SensorLifecycle(SensorPhase.NotStarted, null), lifecycle(SensorState.NotStarted, 0))
    }

    @Test
    fun failedFromFram() {
        assertEquals(SensorLifecycle(SensorPhase.Failed, null), lifecycle(SensorState.Failed, 100))
    }

    @Test
    fun unknownFromFram() {
        assertEquals(SensorLifecycle(SensorPhase.Unknown, null), lifecycle(SensorState.Unknown, 100))
    }

    @Test
    fun expiredFromFramAndShutDownAreExpiredWithNoTimeLeft() {
        assertEquals(SensorLifecycle(SensorPhase.Expired, 0), lifecycle(SensorState.Expired, 100))
        assertEquals(SensorLifecycle(SensorPhase.Expired, 0), lifecycle(SensorState.ShutDown, 100))
    }

    @Test
    fun framWarmUpIsWarmUpEvenAfterAnHour() {
        assertEquals(SensorLifecycle(SensorPhase.WarmUp, libre2Lifetime - 500), lifecycle(SensorState.WarmUp, 500))
    }

    @Test
    fun warmUpEdgeAt59And60Minutes() {
        assertEquals(SensorLifecycle(SensorPhase.WarmUp, libre2Lifetime - 59), lifecycle(SensorState.Active, 59))
        assertEquals(SensorLifecycle(SensorPhase.Active, libre2Lifetime - 60), lifecycle(SensorState.Active, 60))
    }

    @Test
    fun activeWithMoreThanADayLeft() {
        assertEquals(SensorLifecycle(SensorPhase.Active, 2 * 24 * 60), lifecycle(SensorState.Active, 12 * 24 * 60))
    }

    @Test
    fun endingSoonEdgeAt24HoursLeftAndOneMinuteEitherSide() {
        val at24HoursLeft = libre2Lifetime - 24 * 60
        val oneDay = 24 * 60
        assertEquals(SensorLifecycle(SensorPhase.Active, oneDay + 1), lifecycle(SensorState.Active, at24HoursLeft - 1))
        assertEquals(SensorLifecycle(SensorPhase.Active, oneDay), lifecycle(SensorState.Active, at24HoursLeft))
        assertEquals(
            SensorLifecycle(SensorPhase.EndingSoon, oneDay - 1),
            lifecycle(SensorState.Active, at24HoursLeft + 1),
        )
    }

    @Test
    fun endingSoonOneMinuteBeforeExpiry() {
        assertEquals(SensorLifecycle(SensorPhase.EndingSoon, 1), lifecycle(SensorState.Active, libre2Lifetime - 1))
    }

    @Test
    fun libre2PlusUsesFifteenDayLifetime() {
        val endingAt = libre2PlusLifetime - 24 * 60
        assertEquals(
            SensorLifecycle(SensorPhase.Active, 24 * 60),
            lifecycle(SensorState.Active, endingAt, SensorFamily.Libre2Plus),
        )
        assertEquals(
            SensorLifecycle(SensorPhase.EndingSoon, 24 * 60 - 1),
            lifecycle(SensorState.Active, endingAt + 1, SensorFamily.Libre2Plus),
        )
        assertEquals(
            SensorLifecycle(SensorPhase.Active, libre2PlusLifetime - 60),
            lifecycle(SensorState.Active, 60, SensorFamily.Libre2Plus),
        )
    }

    @Test
    fun libre2LifetimeIsNotLibre2PlusLifetime() {
        // 14 days into a Libre 2 is expired, while a Libre 2 Plus at the same age still runs with one day left.
        assertEquals(SensorLifecycle(SensorPhase.Expired, 0), lifecycle(SensorState.Active, libre2Lifetime))
        assertEquals(
            SensorLifecycle(SensorPhase.Active, libre2PlusLifetime - libre2Lifetime),
            lifecycle(SensorState.Active, libre2Lifetime, SensorFamily.Libre2Plus),
        )
    }

    @Test
    fun expiryByAgeAtTheLifetime() {
        assertEquals(SensorLifecycle(SensorPhase.Expired, 0), lifecycle(SensorState.Active, libre2Lifetime))
        assertEquals(SensorLifecycle(SensorPhase.Expired, 0), lifecycle(SensorState.Active, libre2Lifetime + 1))
        assertEquals(
            SensorLifecycle(SensorPhase.Expired, 0),
            lifecycle(SensorState.Active, libre2PlusLifetime, SensorFamily.Libre2Plus),
        )
    }

    @Test
    fun negativeAgeIsUnknown() {
        assertEquals(SensorLifecycle(SensorPhase.Unknown, null), lifecycle(SensorState.Active, -1))
    }

    @Test
    fun unsupportedFamilyWithRunningSensorIsUnknown() {
        assertEquals(
            SensorLifecycle(SensorPhase.Unknown, null),
            lifecycle(SensorState.Active, 1000, SensorFamily.Unsupported),
        )
        assertEquals(
            SensorLifecycle(SensorPhase.Unknown, null),
            lifecycle(SensorState.WarmUp, 10, SensorFamily.Unsupported),
        )
    }

    @Test
    fun unsupportedFamilyStillReportsTerminalFramStates() {
        assertEquals(
            SensorLifecycle(SensorPhase.NotStarted, null),
            lifecycle(SensorState.NotStarted, 0, SensorFamily.Unsupported),
        )
        assertEquals(
            SensorLifecycle(SensorPhase.Expired, 0),
            lifecycle(SensorState.Expired, 0, SensorFamily.Unsupported),
        )
        assertEquals(
            SensorLifecycle(SensorPhase.Failed, null),
            lifecycle(SensorState.Failed, 0, SensorFamily.Unsupported),
        )
    }

    @Test
    fun onlyActiveAndEndingSoonEmitReadings() {
        val emitting = setOf(SensorPhase.Active, SensorPhase.EndingSoon)
        SensorPhase.entries.forEach { phase ->
            assertEquals(phase in emitting, phase.emitsReadings, phase.name)
            assertEquals(phase in emitting, SensorLifecycle(phase, null).emitsReadings, phase.name)
        }
        assertTrue(lifecycle(SensorState.Active, 1000).emitsReadings)
        assertFalse(lifecycle(SensorState.WarmUp, 10).emitsReadings)
        assertFalse(lifecycle(SensorState.Expired, 10).emitsReadings)
    }
}
