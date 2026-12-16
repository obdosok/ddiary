package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class TargetRangeTest {
    private val range = TargetRange(
        low = GlucoseValue.fromMgDl(70.0),
        high = GlucoseValue.fromMgDl(180.0),
    )

    @Test
    fun defaultIsSeventyTo180MgDl() {
        assertEquals(70.0, TargetRange.DEFAULT.low.mgDl)
        assertEquals(180.0, TargetRange.DEFAULT.high.mgDl)
    }

    @Test
    fun rejectsBoundsOutsideThePlausibleRange() {
        assertFailsWith<IllegalArgumentException> {
            TargetRange(GlucoseValue.fromMgDl(29.9), GlucoseValue.fromMgDl(180.0))
        }
        assertFailsWith<IllegalArgumentException> {
            TargetRange(GlucoseValue.fromMgDl(70.0), GlucoseValue.fromMgDl(500.1))
        }
        assertFailsWith<IllegalArgumentException> {
            TargetRange(GlucoseValue.fromMgDl(70.0), GlucoseValue.fromMgDl(29.9))
        }
        assertFailsWith<IllegalArgumentException> {
            TargetRange(GlucoseValue.fromMgDl(500.1), GlucoseValue.fromMgDl(200.0))
        }
    }

    @Test
    fun rejectsLowEqualOrAboveHigh() {
        assertFailsWith<IllegalArgumentException> {
            TargetRange(GlucoseValue.fromMgDl(100.0), GlucoseValue.fromMgDl(100.0))
        }
        assertFailsWith<IllegalArgumentException> {
            TargetRange(GlucoseValue.fromMgDl(180.0), GlucoseValue.fromMgDl(70.0))
        }
    }

    @Test
    fun orNullReturnsTheRangeWhenBothBoundsArePlausibleAndOrdered() {
        assertEquals(
            range,
            TargetRange.orNull(GlucoseValue.fromMgDl(70.0), GlucoseValue.fromMgDl(180.0)),
        )
    }

    @Test
    fun orNullReturnsNullWhenLowIsOutsideThePlausibleRange() {
        assertNull(TargetRange.orNull(GlucoseValue.fromMgDl(29.9), GlucoseValue.fromMgDl(180.0)))
        assertNull(TargetRange.orNull(GlucoseValue.fromMgDl(500.1), GlucoseValue.fromMgDl(200.0)))
    }

    @Test
    fun orNullReturnsNullWhenHighIsOutsideThePlausibleRange() {
        assertNull(TargetRange.orNull(GlucoseValue.fromMgDl(70.0), GlucoseValue.fromMgDl(500.1)))
        assertNull(TargetRange.orNull(GlucoseValue.fromMgDl(70.0), GlucoseValue.fromMgDl(29.9)))
    }

    @Test
    fun orNullReturnsNullWhenLowIsNotBelowHigh() {
        assertNull(TargetRange.orNull(GlucoseValue.fromMgDl(100.0), GlucoseValue.fromMgDl(100.0)))
        assertNull(TargetRange.orNull(GlucoseValue.fromMgDl(180.0), GlucoseValue.fromMgDl(70.0)))
    }

    @Test
    fun statusOfTreatsBothBoundsAsInclusive() {
        assertEquals(RangeStatus.IN_RANGE, range.statusOf(GlucoseValue.fromMgDl(70.0), GlucosePlausibilityStatus.OK))
        assertEquals(RangeStatus.IN_RANGE, range.statusOf(GlucoseValue.fromMgDl(180.0), GlucosePlausibilityStatus.OK))
        assertEquals(RangeStatus.IN_RANGE, range.statusOf(GlucoseValue.fromMgDl(120.0), GlucosePlausibilityStatus.OK))
    }

    @Test
    fun statusOfClassifiesJustOutsideTheBounds() {
        assertEquals(RangeStatus.BELOW, range.statusOf(GlucoseValue.fromMgDl(69.9), GlucosePlausibilityStatus.OK))
        assertEquals(RangeStatus.ABOVE, range.statusOf(GlucoseValue.fromMgDl(180.1), GlucosePlausibilityStatus.OK))
    }

    @Test
    fun statusOfMapsLoBelowAndHiAboveRegardlessOfValue() {
        assertEquals(RangeStatus.BELOW, range.statusOf(GlucoseValue.fromMgDl(120.0), GlucosePlausibilityStatus.LO))
        assertEquals(RangeStatus.BELOW, range.statusOf(GlucoseValue.fromMgDl(500.0), GlucosePlausibilityStatus.LO))
        assertEquals(RangeStatus.ABOVE, range.statusOf(GlucoseValue.fromMgDl(120.0), GlucosePlausibilityStatus.HI))
        assertEquals(RangeStatus.ABOVE, range.statusOf(GlucoseValue.fromMgDl(30.0), GlucosePlausibilityStatus.HI))
    }
}
