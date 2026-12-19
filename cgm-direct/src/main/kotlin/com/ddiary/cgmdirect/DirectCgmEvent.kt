package com.ddiary.cgmdirect

/** Events of direct sensor reading (spec 0008); times are UTC epoch milliseconds from the injected `Clock`. */
sealed interface DirectCgmEvent {
    data class SensorScanned(
        val serial: SensorSerial,
        val family: SensorFamily,
        val state: SensorState,
        val sensorAgeMinutes: Int,
        val captureTimeUtcMs: Long,
    ) : DirectCgmEvent

    /** [factoryMgDl] is the factory-scale value in mg/dL, never rounded. */
    data class MinuteReading(
        val serial: SensorSerial,
        val sensorMinute: Int,
        val timeUtcMs: Long,
        val factoryMgDl: Double,
    ) : DirectCgmEvent

    data class Backfill(val serial: SensorSerial, val readings: List<MinuteReading>) : DirectCgmEvent

    data class LinkState(
        val serial: SensorSerial,
        val status: LinkStatus,
        val lastPacketTimeUtcMs: Long?,
    ) : DirectCgmEvent

    data class Refused(val reason: RefusalReason) : DirectCgmEvent
}
