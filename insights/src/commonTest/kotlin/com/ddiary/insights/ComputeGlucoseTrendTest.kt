package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ComputeGlucoseTrendTest {
    private val now = 300_000_000L

    @Test
    fun risingAtNormalFiveMinuteCadence() {
        val trend = assertNotNull(
            computeGlucoseTrend(
                readings = fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)),
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(5.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING, trend.arrow)
    }

    @Test
    fun fallingAtNormalFiveMinuteCadence() {
        val trend = assertNotNull(
            computeGlucoseTrend(
                readings = fiveMinuteSeries(listOf(115.0, 115.0, 115.0, 110.0)),
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(-5.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.FALLING, trend.arrow)
    }

    @Test
    fun flatAtNormalFiveMinuteCadence() {
        val trend = assertNotNull(
            computeGlucoseTrend(
                readings = fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 110.0)),
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(0.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.FLAT, trend.arrow)
    }

    @Test
    fun arrowBandsUseExactBoundaries() {
        val cases = listOf(
            4.99 to TrendArrow.FLAT,
            -4.99 to TrendArrow.FLAT,
            5.0 to TrendArrow.RISING,
            -5.0 to TrendArrow.FALLING,
            8.99 to TrendArrow.RISING,
            -8.99 to TrendArrow.FALLING,
            9.0 to TrendArrow.RISING_FAST,
            -9.0 to TrendArrow.FALLING_FAST,
            17.99 to TrendArrow.RISING_FAST,
            -17.99 to TrendArrow.FALLING_FAST,
            18.0 to TrendArrow.RISING_VERY_FAST,
            -18.0 to TrendArrow.FALLING_VERY_FAST,
        )

        for ((delta, expectedArrow) in cases) {
            val trend = assertNotNull(
                computeGlucoseTrend(
                    readings = fiveMinuteSeries(listOf(100.0, 100.0, 100.0, 100.0 + delta)),
                    nowUtcEpochMs = now,
                ),
                "delta=$delta",
            )
            assertEquals(expectedArrow, trend.arrow, "delta=$delta")
            assertEquals(delta, trend.delta5MgDl, DELTA_TOLERANCE, "delta=$delta")
        }
    }

    @Test
    fun oneMinuteCadencePicksTheReadingClosestToFiveMinutesBeforeLatest() {
        val values = (0..10).map { 100.0 + it * 5.0 }
        val trend = assertNotNull(
            computeGlucoseTrend(
                readings = oneMinuteSeries(values),
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(25.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING_VERY_FAST, trend.arrow)
    }

    @Test
    fun equidistantReferenceCandidatesPickTheLaterReading() {
        val readings = listOf(
            reading("oldest", -9 * MINUTE_MS, 100.0),
            reading("before", -8 * MINUTE_MS, 100.0),
            reading("earlier-tie", -6 * MINUTE_MS, 110.0),
            reading("later-tie", -4 * MINUTE_MS, 120.0),
            reading("latest", 0L, 130.0),
        )

        val trend = assertNotNull(computeGlucoseTrend(readings, now))

        assertEquals(10.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING_FAST, trend.arrow)
    }

    @Test
    fun aSingleSpikeAtTheLatestMovesTheArrow() {
        val trend = assertNotNull(
            computeGlucoseTrend(
                readings = fiveMinuteSeries(listOf(100.0, 100.0, 100.0, 120.0)),
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(20.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING_VERY_FAST, trend.arrow)
    }

    @Test
    fun noReferenceWithinToleranceYieldsNoTrend() {
        val readings = listOf(
            reading("old1", -15 * MINUTE_MS, 100.0),
            reading("old2", -10 * MINUTE_MS, 100.0),
            reading("too-early", -8 * MINUTE_MS, 110.0),
            reading("latest", 0L, 110.0),
        )

        assertNull(computeGlucoseTrend(readings, now))
    }

    @Test
    fun referenceAtBothToleranceEdgesIsKept() {
        for (referenceOffsetMs in listOf(-DELTA_MS + TOLERANCE_MS, -DELTA_MS - TOLERANCE_MS)) {
            val readings = listOf(
                reading("old1", -15 * MINUTE_MS, 100.0),
                reading("old2", -10 * MINUTE_MS, 100.0),
                reading("reference", referenceOffsetMs, 110.0),
                reading("latest", 0L, 120.0),
            )

            val trend = assertNotNull(computeGlucoseTrend(readings, now), "offset=$referenceOffsetMs")

            assertEquals(10.0, trend.delta5MgDl, DELTA_TOLERANCE, "offset=$referenceOffsetMs")
            assertEquals(TrendArrow.RISING_FAST, trend.arrow, "offset=$referenceOffsetMs")
        }
    }

    @Test
    fun referenceOneSecondBeyondToleranceIsRejected() {
        for (referenceOffsetMs in listOf(-DELTA_MS + TOLERANCE_MS + 1_000L, -DELTA_MS - TOLERANCE_MS - 1_000L)) {
            val readings = listOf(
                reading("old1", -15 * MINUTE_MS, 100.0),
                reading("old2", -10 * MINUTE_MS, 100.0),
                reading("reference", referenceOffsetMs, 110.0),
                reading("latest", 0L, 110.0),
            )

            assertNull(computeGlucoseTrend(readings, now), "offset=$referenceOffsetMs")
        }
    }

    @Test
    fun twoReadingsFiveMinutesApartAreEnough() {
        val readings = listOf(
            reading("reference", -DELTA_MS, 100.0),
            reading("latest", 0L, 110.0),
        )

        val trend = assertNotNull(computeGlucoseTrend(readings, now))

        assertEquals(10.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING_FAST, trend.arrow)
    }

    @Test
    fun latestExactlySixMinutesOldStillHasTrend() {
        val trend = assertNotNull(
            computeGlucoseTrend(
                readings = fiveMinuteSeries(
                    values = listOf(110.0, 110.0, 110.0, 115.0),
                    latestOffsetMs = -MAX_AGE_MS,
                ),
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(5.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING, trend.arrow)
    }

    @Test
    fun latestJustOverSixMinutesOldHasNoTrend() {
        assertNull(
            computeGlucoseTrend(
                readings = fiveMinuteSeries(
                    values = listOf(110.0, 110.0, 115.0, 115.0),
                    latestOffsetMs = -MAX_AGE_MS - 1_000L,
                ),
                nowUtcEpochMs = now,
            ),
        )
    }

    @Test
    fun futureReadingsAreIgnored() {
        val readings = fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)) + listOf(
            reading("future-ok", MINUTE_MS, 300.0),
            reading("future-lo", 2 * MINUTE_MS, 300.0, status = GlucosePlausibilityStatus.LO),
        )

        val trend = assertNotNull(computeGlucoseTrend(readings, now))

        assertEquals(5.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING, trend.arrow)
    }

    @Test
    fun implausibleReadingsAreIgnored() {
        val readings = fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)) + listOf(
            reading(
                id = "zz-implausible",
                offsetMs = 0L,
                mgDl = 400.0,
                status = GlucosePlausibilityStatus.IMPLAUSIBLE,
            ),
        )

        val trend = assertNotNull(computeGlucoseTrend(readings, now))

        assertEquals(5.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING, trend.arrow)
    }

    @Test
    fun manualReadingsAreIgnored() {
        val readings = fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)) + listOf(
            readingOfSource(
                id = "zz-manual",
                offsetMs = -2 * MINUTE_MS,
                mgDl = 200.0,
                source = SourceId.MANUAL,
            ),
        )

        val trend = assertNotNull(computeGlucoseTrend(readings, now))

        assertEquals(5.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING, trend.arrow)
    }

    @Test
    fun newestFingerstickHidesTrend() {
        val readings = fiveMinuteSeries(
            values = listOf(110.0, 110.0, 110.0, 115.0),
            latestOffsetMs = -MINUTE_MS,
        ) + listOf(
            readingOfSource(
                id = "manual",
                offsetMs = 0L,
                mgDl = 200.0,
                source = SourceId.MANUAL,
            ),
        )

        assertNull(computeGlucoseTrend(readings, now))
    }

    @Test
    fun implausibleNewestManualReadingDoesNotHideTrend() {
        val readings = fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)) + listOf(
            readingOfSource(
                id = "zz-manual",
                offsetMs = 0L,
                mgDl = 400.0,
                source = SourceId.MANUAL,
                status = GlucosePlausibilityStatus.IMPLAUSIBLE,
            ),
        )

        val trend = assertNotNull(computeGlucoseTrend(readings, now))

        assertEquals(5.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING, trend.arrow)
    }

    @Test
    fun newestAutomaticReadingLoOrHiYieldsNoTrend() {
        val base = fiveMinuteSeries(
            values = listOf(110.0, 110.0, 115.0, 115.0),
            latestOffsetMs = -MINUTE_MS,
        )
        for (status in listOf(GlucosePlausibilityStatus.LO, GlucosePlausibilityStatus.HI)) {
            val flagged = reading("flagged", 0L, 300.0, status = status)

            assertNull(computeGlucoseTrend(base + flagged, now), "status=$status")
        }
    }

    @Test
    fun otherChannelsOfTheSameSourceNeverMixIn() {
        val ownChannel = listOf(
            reading("own-old1", -15 * MINUTE_MS, 100.0),
            reading("own-old2", -10 * MINUTE_MS, 100.0),
            reading("own-reference", -6 * MINUTE_MS, 110.0),
            reading("own-latest", 0L, 120.0),
        )
        val intrusive = listOf(
            reading("other-a", -12 * MINUTE_MS, 300.0, sourceChannel = "sensor-2"),
            reading("other-b", -5 * MINUTE_MS, 300.0, sourceChannel = "sensor-2"),
            reading("other-c", -MINUTE_MS, 300.0, sourceChannel = "sensor-2"),
            reading("null-a", -9 * MINUTE_MS, 300.0, sourceChannel = null),
            reading("null-b", -3 * MINUTE_MS, 300.0, sourceChannel = null),
        )

        val trend = assertNotNull(computeGlucoseTrend(ownChannel + intrusive, now))

        assertEquals(10.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING_FAST, trend.arrow)
    }

    @Test
    fun otherSourceReadingsNeverMixIntoTheChannel() {
        val ownSource = listOf(
            reading("own-old1", -15 * MINUTE_MS, 100.0),
            reading("own-old2", -10 * MINUTE_MS, 100.0),
            reading("own-reference", -6 * MINUTE_MS, 110.0),
            reading("own-latest", 0L, 120.0),
        )
        val otherSource = listOf(
            readingOfSource("other-a", -12 * MINUTE_MS, 300.0, SourceId.NIGHTSCOUT),
            readingOfSource("other-b", -5 * MINUTE_MS, 300.0, SourceId.NIGHTSCOUT),
            readingOfSource("other-c", -MINUTE_MS, 300.0, SourceId.NIGHTSCOUT),
        )

        val trend = assertNotNull(computeGlucoseTrend(ownSource + otherSource, now))

        assertEquals(10.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING_FAST, trend.arrow)
    }

    @Test
    fun nullChannelOnlyMatchesNull() {
        val ownChannel = listOf(
            reading("own-old1", -15 * MINUTE_MS, 100.0, sourceChannel = null),
            reading("own-old2", -10 * MINUTE_MS, 100.0, sourceChannel = null),
            reading("own-reference", -6 * MINUTE_MS, 110.0, sourceChannel = null),
            reading("own-latest", 0L, 120.0, sourceChannel = null),
        )
        val intrusive = listOf(
            reading("other-a", -12 * MINUTE_MS, 300.0, sourceChannel = "sensor-1"),
            reading("other-b", -5 * MINUTE_MS, 300.0, sourceChannel = "sensor-1"),
            reading("other-c", -MINUTE_MS, 300.0, sourceChannel = "sensor-1"),
        )

        val trend = assertNotNull(computeGlucoseTrend(ownChannel + intrusive, now))

        assertEquals(10.0, trend.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING_FAST, trend.arrow)
    }

    @Test
    fun noAutomaticOkReadingYieldsNoTrend() {
        val manualOnly = listOf(readingOfSource("manual", 0L, 120.0, SourceId.MANUAL))
        val implausibleOnly = listOf(
            reading("implausible", 0L, 120.0, status = GlucosePlausibilityStatus.IMPLAUSIBLE),
        )

        assertNull(computeGlucoseTrend(emptyList(), now))
        assertNull(computeGlucoseTrend(manualOnly, now))
        assertNull(computeGlucoseTrend(implausibleOnly, now))
    }

    private fun fiveMinuteSeries(
        values: List<Double>,
        latestOffsetMs: Long = 0L,
        sourceChannel: String? = DEFAULT_CHANNEL,
    ): List<GlucoseReading> = values.mapIndexed { index, mgDl ->
        val stepsBeforeLatest = values.lastIndex - index
        reading(
            id = "reading-$index",
            offsetMs = latestOffsetMs - stepsBeforeLatest * FIVE_MINUTES_MS,
            mgDl = mgDl,
            sourceChannel = sourceChannel,
        )
    }

    private fun oneMinuteSeries(
        values: List<Double>,
        latestOffsetMs: Long = 0L,
        sourceChannel: String? = DEFAULT_CHANNEL,
    ): List<GlucoseReading> = values.mapIndexed { index, mgDl ->
        val minutesBeforeLatest = values.lastIndex - index
        reading(
            id = "minute-$index",
            offsetMs = latestOffsetMs - minutesBeforeLatest * MINUTE_MS,
            mgDl = mgDl,
            sourceChannel = sourceChannel,
        )
    }

    private fun reading(
        id: String,
        offsetMs: Long,
        mgDl: Double,
        sourceChannel: String? = DEFAULT_CHANNEL,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs = now + offsetMs, utcOffsetSeconds = 0),
        source = SourceId.CGM_DIRECT,
        externalId = null,
        updatedAtMs = 1_000L,
        sourceChannel = sourceChannel,
    )

    private fun readingOfSource(
        id: String,
        offsetMs: Long,
        mgDl: Double,
        source: SourceId,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = reading(id, offsetMs, mgDl, status = status).copy(source = source)

    private companion object {
        const val MINUTE_MS = 60L * 1_000L
        const val FIVE_MINUTES_MS = 5L * MINUTE_MS
        const val DELTA_MS = 5L * MINUTE_MS
        const val MAX_AGE_MS = 6L * MINUTE_MS
        const val TOLERANCE_MS = 150L * 1_000L
        const val DELTA_TOLERANCE = 1e-9
        const val DEFAULT_CHANNEL = "sensor-1"
    }
}
