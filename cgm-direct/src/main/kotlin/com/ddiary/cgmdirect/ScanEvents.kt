package com.ddiary.cgmdirect

/** Maps a validated decode to the events of a scan (spec 0008 item 19). */
internal object ScanEvents {
    fun from(serial: SensorSerial, family: SensorFamily, decoded: DecodedFram): List<DirectCgmEvent> {
        val image = decoded.image
        val scanned = DirectCgmEvent.SensorScanned(
            serial, family, image.state, image.ageMinutes, image.captureTimeUtcMs,
        )
        val phase = SensorLifecycle.from(image.state, image.ageMinutes, family).phase
        return when {
            phase == SensorPhase.NotStarted -> listOf(scanned, refused(RefusalReason.NotStarted))
            phase == SensorPhase.Failed -> listOf(scanned, refused(RefusalReason.SensorFailed))
            phase.emitsReadings -> listOf(scanned, DirectCgmEvent.Backfill(serial, decoded.readings))
            else -> listOf(scanned)
        }
    }

    fun refused(reason: RefusalReason) = DirectCgmEvent.Refused(reason)
}
