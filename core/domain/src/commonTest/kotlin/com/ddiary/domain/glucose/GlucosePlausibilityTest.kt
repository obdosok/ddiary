package com.ddiary.domain.glucose

import com.ddiary.domain.SourceId
import kotlin.test.Test
import kotlin.test.assertEquals

class GlucosePlausibilityTest {

    private fun assertClassifies(
        expected: GlucosePlausibilityStatus,
        source: SourceId,
        vararg values: Double,
        sourceFlag: GlucoseSourceFlag? = null,
    ) {
        for (raw in values) {
            assertEquals(
                expected,
                classifyGlucosePlausibility(RawGlucoseReading(mgDl = raw, source = source, sourceFlag = sourceFlag)),
                "Expected $expected for raw value $raw from ${source.value}",
            )
        }
    }

    @Test
    fun classifiesReadingsWithinPlausibleBoundariesAsOk() {
        assertClassifies(GlucosePlausibilityStatus.OK, SourceId.CGM_DIRECT, 30.0, 120.0, 500.0)
        assertClassifies(GlucosePlausibilityStatus.OK, SourceId.MANUAL, 30.0, 120.0, 500.0)
    }

    @Test
    fun classifiesAutomaticReadingsOutsideBoundariesAsImplausible() {
        assertClassifies(GlucosePlausibilityStatus.IMPLAUSIBLE, SourceId.CGM_DIRECT, 29.9, 500.1, 900.0)
        assertClassifies(GlucosePlausibilityStatus.IMPLAUSIBLE, SourceId.NIGHTSCOUT, 29.9, 500.1)
    }

    @Test
    fun classifiesPositiveManualReadingsOutsideBoundariesAsOutOfRange() {
        assertClassifies(GlucosePlausibilityStatus.OUT_OF_RANGE, SourceId.MANUAL, 0.1, 29.9, 500.1, 900.0)
    }

    @Test
    fun classifiesInvalidValuesAsImplausibleWithoutThrowingForAnySource() {
        val invalid = doubleArrayOf(-10.0, 0.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        assertClassifies(GlucosePlausibilityStatus.IMPLAUSIBLE, SourceId.CGM_DIRECT, *invalid)
        assertClassifies(GlucosePlausibilityStatus.IMPLAUSIBLE, SourceId.MANUAL, *invalid)
    }

    @Test
    fun sensorFlagsTakePrecedenceOverValueAndSource() {
        for (source in listOf(SourceId.CGM_DIRECT, SourceId.MANUAL)) {
            assertClassifies(
                GlucosePlausibilityStatus.LO,
                source,
                20.0,
                120.0,
                Double.NaN,
                sourceFlag = GlucoseSourceFlag.LO,
            )
            assertClassifies(
                GlucosePlausibilityStatus.HI,
                source,
                520.0,
                120.0,
                Double.POSITIVE_INFINITY,
                sourceFlag = GlucoseSourceFlag.HI,
            )
        }
    }

    @Test
    fun exposesThePlausibleRangeBoundsAsPublicConstants() {
        assertEquals(30.0, MIN_PLAUSIBLE_MG_DL)
        assertEquals(500.0, MAX_PLAUSIBLE_MG_DL)
    }

    @Test
    fun classifiesTheExactPlausibleRangeBoundariesAsOk() {
        assertClassifies(GlucosePlausibilityStatus.OK, SourceId.MANUAL, 30.0, 500.0)
        assertClassifies(GlucosePlausibilityStatus.OK, SourceId.NIGHTSCOUT, 30.0, 500.0)
    }

    @Test
    fun classifiesValuesJustOutsideThePlausibleRangeBySource() {
        assertClassifies(GlucosePlausibilityStatus.OUT_OF_RANGE, SourceId.MANUAL, 29.9, 500.1)
        assertClassifies(GlucosePlausibilityStatus.IMPLAUSIBLE, SourceId.NIGHTSCOUT, 29.9, 500.1)
    }
}
