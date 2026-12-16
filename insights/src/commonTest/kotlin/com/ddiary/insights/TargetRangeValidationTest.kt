package com.ddiary.insights

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TargetRangeValidationTest {
    @Test
    fun mgDlBoundsAtTheirEdgesAreValid() {
        val full = assertIs<TargetRangeCheck.Valid>(
            validateTargetRange(30.0, 500.0, DisplayUnit.MG_DL),
        )
        assertEquals(30.0, full.range.low.mgDl)
        assertEquals(500.0, full.range.high.mgDl)

        val lowAtMin = assertIs<TargetRangeCheck.Valid>(
            validateTargetRange(30.0, 180.0, DisplayUnit.MG_DL),
        )
        assertEquals(30.0, lowAtMin.range.low.mgDl)

        val highAtMax = assertIs<TargetRangeCheck.Valid>(
            validateTargetRange(70.0, 500.0, DisplayUnit.MG_DL),
        )
        assertEquals(500.0, highAtMax.range.high.mgDl)
    }

    @Test
    fun mgDlBoundsJustOutsideAreOutOfBounds() {
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.OUT_OF_BOUNDS, high = null, orderError = false),
            validateTargetRange(29.9, 180.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.OUT_OF_BOUNDS, high = null, orderError = false),
            validateTargetRange(500.1, 500.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = BoundError.OUT_OF_BOUNDS, orderError = false),
            validateTargetRange(70.0, 500.1, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = BoundError.OUT_OF_BOUNDS, orderError = false),
            validateTargetRange(30.0, 29.9, DisplayUnit.MG_DL),
        )
    }

    @Test
    fun mmolLBoundsAtTheirEdgesAreValid() {
        val full = assertIs<TargetRangeCheck.Valid>(
            validateTargetRange(1.7, 27.8, DisplayUnit.MMOL_L),
        )
        assertEquals(1.7 * GlucoseValue.MG_DL_PER_MMOL_L, full.range.low.mgDl)
        assertEquals(500.0, full.range.high.mgDl)
        assertEquals(1.7, full.range.low.mmolL)

        val lowAtMin = assertIs<TargetRangeCheck.Valid>(
            validateTargetRange(1.7, 10.0, DisplayUnit.MMOL_L),
        )
        assertEquals(1.7 * GlucoseValue.MG_DL_PER_MMOL_L, lowAtMin.range.low.mgDl)
    }

    @Test
    fun mmolLBoundsJustOutsideAreOutOfBounds() {
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.OUT_OF_BOUNDS, high = null, orderError = false),
            validateTargetRange(1.69, 10.0, DisplayUnit.MMOL_L),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = BoundError.OUT_OF_BOUNDS, orderError = false),
            validateTargetRange(5.0, 27.81, DisplayUnit.MMOL_L),
        )
    }

    @Test
    fun mmolLConversionClampsButNeverRounds() {
        val converted = assertIs<TargetRangeCheck.Valid>(
            validateTargetRange(5.5, 27.8, DisplayUnit.MMOL_L),
        )
        assertEquals(5.5 * GlucoseValue.MG_DL_PER_MMOL_L, converted.range.low.mgDl)
        assertEquals(500.0, converted.range.high.mgDl)
    }

    @Test
    fun nullFieldsAreMissing() {
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.MISSING, high = null, orderError = false),
            validateTargetRange(null, 180.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = BoundError.MISSING, orderError = false),
            validateTargetRange(70.0, null, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.MISSING, high = BoundError.MISSING, orderError = false),
            validateTargetRange(null, null, DisplayUnit.MMOL_L),
        )
    }

    @Test
    fun nonFiniteFieldsAreOutOfBounds() {
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.OUT_OF_BOUNDS, high = null, orderError = false),
            validateTargetRange(Double.NaN, 180.0, DisplayUnit.MG_DL),
        )
    }

    @Test
    fun displayBoundsMatchTheValidationEdges() {
        assertEquals(30.0, targetRangeDisplayBounds(DisplayUnit.MG_DL).start)
        assertEquals(500.0, targetRangeDisplayBounds(DisplayUnit.MG_DL).endInclusive)
        assertEquals(1.7, targetRangeDisplayBounds(DisplayUnit.MMOL_L).start)
        assertEquals(27.8, targetRangeDisplayBounds(DisplayUnit.MMOL_L).endInclusive)
    }

    @Test
    fun equalAndReversedBoundsAreOrderErrors() {
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            validateTargetRange(100.0, 100.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            validateTargetRange(180.0, 70.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            validateTargetRange(30.0, 30.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            validateTargetRange(500.0, 500.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            validateTargetRange(27.8, 27.8, DisplayUnit.MMOL_L),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            validateTargetRange(10.0, 5.0, DisplayUnit.MMOL_L),
        )
    }

    @Test
    fun orderErrorNeedsBothBoundsPresentAndInBounds() {
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = BoundError.MISSING, orderError = false),
            validateTargetRange(180.0, null, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.OUT_OF_BOUNDS, high = null, orderError = false),
            validateTargetRange(600.0, 70.0, DisplayUnit.MG_DL),
        )
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = BoundError.OUT_OF_BOUNDS, orderError = false),
            validateTargetRange(180.0, 20.0, DisplayUnit.MG_DL),
        )
    }
}
