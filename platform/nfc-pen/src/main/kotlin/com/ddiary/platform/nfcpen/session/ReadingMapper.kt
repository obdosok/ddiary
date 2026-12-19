package com.ddiary.platform.nfcpen.session

import com.ddiary.domain.EventTime
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.insulin.PenDoseReading
import com.ddiary.platform.nfcpen.PenLimits
import com.ddiary.platform.nfcpen.wire.PenDoseEntry

/**
 * Maps raw entries onto the phone's clock: instant = scan time - (report time - entry time) seconds; invalid, future
 * and over-12-month entries are dropped (spec 0005 section 5 "Bounds").
 */
internal class ReadingMapper(private val scanTimeUtcMs: Long, private val utcOffsetSeconds: Int) {
    fun map(reportTimeSeconds: Long, entry: ByteArray): PenDoseReading? {
        val decoded = PenDoseEntry.parse(entry) as? PenDoseEntry.Decoded ?: return null
        val units = decoded.units
        val instant = scanTimeUtcMs - (reportTimeSeconds - decoded.relativeSeconds) * MILLIS_PER_SECOND
        val plausible = units > 0.0 && units <= PenLimits.MAX_UNITS &&
            instant <= scanTimeUtcMs && instant >= scanTimeUtcMs - PenLimits.MAX_AGE_MS
        return if (plausible) {
            PenDoseReading(decoded.relativeSeconds, InsulinUnits(units), EventTime(instant, utcOffsetSeconds))
        } else {
            null
        }
    }

    private companion object {
        private const val MILLIS_PER_SECOND = 1_000L
    }
}
