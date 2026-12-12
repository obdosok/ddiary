package com.ddiary.domain.glucose

import kotlin.test.Test
import kotlin.test.assertEquals

class GlucosePlausibilityTest {

    @Test
    fun classifiesNormalReadingAsOk() {
        assertEquals(
            GlucosePlausibilityStatus.OK,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = 120.0)),
        )
    }

    @Test
    fun classifiesPlausibleBoundaryValuesAsOk() {
        assertEquals(
            GlucosePlausibilityStatus.OK,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = 30.0)),
        )
        assertEquals(
            GlucosePlausibilityStatus.OK,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = 500.0)),
        )
    }

    @Test
    fun classifiesJustOutsideBoundariesAsImplausible() {
        assertEquals(
            GlucosePlausibilityStatus.IMPLAUSIBLE,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = 29.9)),
        )
        assertEquals(
            GlucosePlausibilityStatus.IMPLAUSIBLE,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = 500.1)),
        )
    }

    @Test
    fun classifiesInvalidValuesAsImplausibleWithoutThrowing() {
        val invalidReadings = listOf(-10.0, 0.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 900.0)
        for (raw in invalidReadings) {
            assertEquals(
                GlucosePlausibilityStatus.IMPLAUSIBLE,
                classifyGlucosePlausibility(RawGlucoseReading(mgDl = raw)),
                "Expected IMPLAUSIBLE for raw value $raw",
            )
        }
    }

    @Test
    fun classifiesSourceFlagsLoAndHi() {
        assertEquals(
            GlucosePlausibilityStatus.LO,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = 20.0, sourceFlag = GlucoseSourceFlag.LO)),
        )
        assertEquals(
            GlucosePlausibilityStatus.LO,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = Double.NaN, sourceFlag = GlucoseSourceFlag.LO)),
        )
        assertEquals(
            GlucosePlausibilityStatus.HI,
            classifyGlucosePlausibility(RawGlucoseReading(mgDl = 520.0, sourceFlag = GlucoseSourceFlag.HI)),
        )
        assertEquals(
            GlucosePlausibilityStatus.HI,
            classifyGlucosePlausibility(
                RawGlucoseReading(mgDl = Double.POSITIVE_INFINITY, sourceFlag = GlucoseSourceFlag.HI),
            ),
        )
    }
}
