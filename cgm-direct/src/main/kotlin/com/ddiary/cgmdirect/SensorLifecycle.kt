package com.ddiary.cgmdirect

private const val MINUTES_PER_HOUR = 60
private const val HOURS_PER_DAY = 24
private const val MINUTES_PER_DAY = MINUTES_PER_HOUR * HOURS_PER_DAY
private const val LIBRE_2_LIFETIME_DAYS = 14
private const val LIBRE_2_PLUS_LIFETIME_DAYS = 15
private const val WARM_UP_MINUTES = 60
private const val ENDING_SOON_MINUTES = MINUTES_PER_DAY

/**
 * Phase and time left of one sensor session (spec 0008 item 19). [timeLeftMinutes] is the family
 * lifetime minus the age for warm-up and running phases, `0` once expired, and `null` where the
 * lifetime does not apply (not started, failed, unknown).
 */
data class SensorLifecycle(val phase: SensorPhase, val timeLeftMinutes: Int?) {
    val emitsReadings: Boolean
        get() = phase.emitsReadings

    companion object {
        /**
         * Derives the lifecycle from the FRAM state byte, the sensor age in minutes and the family.
         * The FRAM state wins where it is terminal; an age the lifetime cannot place (negative, or
         * a family without a known lifetime) gives [SensorPhase.Unknown].
         */
        fun from(state: SensorState, ageMinutes: Int, family: SensorFamily): SensorLifecycle = when (state) {
            SensorState.NotStarted -> SensorLifecycle(SensorPhase.NotStarted, null)
            SensorState.Failed -> SensorLifecycle(SensorPhase.Failed, null)
            SensorState.Unknown -> SensorLifecycle(SensorPhase.Unknown, null)
            SensorState.Expired, SensorState.ShutDown -> SensorLifecycle(SensorPhase.Expired, 0)
            SensorState.WarmUp, SensorState.Active -> fromRunning(state, ageMinutes, family)
        }

        private fun fromRunning(state: SensorState, ageMinutes: Int, family: SensorFamily): SensorLifecycle {
            val lifetime = lifetimeMinutes(family)
            return when {
                lifetime == null || ageMinutes < 0 -> SensorLifecycle(SensorPhase.Unknown, null)
                ageMinutes >= lifetime -> SensorLifecycle(SensorPhase.Expired, 0)
                else -> runningPhase(state, ageMinutes, lifetime - ageMinutes)
            }
        }

        private fun runningPhase(state: SensorState, ageMinutes: Int, timeLeft: Int): SensorLifecycle {
            val isWarmUp = state == SensorState.WarmUp || ageMinutes < WARM_UP_MINUTES
            return when {
                isWarmUp -> SensorLifecycle(SensorPhase.WarmUp, timeLeft)
                timeLeft < ENDING_SOON_MINUTES -> SensorLifecycle(SensorPhase.EndingSoon, timeLeft)
                else -> SensorLifecycle(SensorPhase.Active, timeLeft)
            }
        }

        private fun lifetimeMinutes(family: SensorFamily): Int? = when (family) {
            SensorFamily.Libre2 -> LIBRE_2_LIFETIME_DAYS * MINUTES_PER_DAY
            SensorFamily.Libre2Plus -> LIBRE_2_PLUS_LIFETIME_DAYS * MINUTES_PER_DAY
            SensorFamily.Unsupported -> null
        }
    }
}
