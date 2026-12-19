package com.ddiary.calibration

import com.ddiary.dataf.SensorReading
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceEvent

/** The Level A event of one sensor slot; the external ID is stable so a higher [revision] replaces the value. */
internal fun directGlucoseEvent(serial: String, reading: SensorReading, revision: Long, mgDl: Double) =
    GlucoseSourceEvent.Active(
        source = SourceId.CGM_DIRECT,
        externalId = "libre2:$serial:${reading.sensorMinute}",
        sourceRevision = revision,
        eventTime = reading.time,
        mgDl = mgDl,
    )
