package com.ddiary.forecast

import com.ddiary.model.ModelVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val version = ModelVersion("band-personal", 3)

private fun stats(n: Int, p10: Double, p90: Double) = ErrorStats(n, 0.0, 0.0, 0.0, p10, p90)

private fun report(vararg rows: Triple<Int, Int, Pair<Double, Double>>) = BacktestReport(
    evaluated = 0,
    skipped = 0,
    byGroup = mapOf(
        BacktestGroup.ALL to rows.map { (horizon, n, p) ->
            HorizonStats(horizon, stats(n, p.first, p.second), stats(n, 0.0, 0.0))
        },
    ),
)

class BandTableFromBacktestTest {
    @Test
    fun anchorsFollowThePercentiles() {
        val table = BandTable.fromBacktest(
            report(Triple(30, 40, -10.0 to 12.0), Triple(60, 40, -25.0 to 30.0)),
            version,
        )!!
        assertEquals(version, table.version)
        assertEquals(
            listOf(BandAnchor(0, 0.0, 0.0), BandAnchor(30, -12.0, 10.0), BandAnchor(60, -30.0, 25.0)),
            table.anchors,
        )
    }

    @Test
    fun signsAreClampedAroundZero() {
        val table = BandTable.fromBacktest(report(Triple(30, 40, 5.0 to -3.0)), version)!!
        assertEquals(BandAnchor(30, 0.0, 0.0), table.anchors.last())
    }

    @Test
    fun widthNeverNarrowsWithTheHorizon() {
        val table = BandTable.fromBacktest(
            report(Triple(30, 40, -20.0 to 25.0), Triple(60, 40, -15.0 to 30.0), Triple(90, 40, -40.0 to 10.0)),
            version,
        )!!
        assertEquals(
            listOf(BandAnchor(30, -25.0, 20.0), BandAnchor(60, -30.0, 20.0), BandAnchor(90, -30.0, 40.0)),
            table.anchors.drop(1),
        )
    }

    @Test
    fun aHorizonBelowMinSamplesCutsTheTable() {
        val table = BandTable.fromBacktest(
            report(Triple(30, 40, -10.0 to 10.0), Triple(60, 29, -20.0 to 20.0), Triple(90, 99, -30.0 to 30.0)),
            version,
        )!!
        assertEquals(listOf(0, 30), table.anchors.map { it.minutes })
    }

    @Test
    fun exactlyMinSamplesQualifies() {
        val table = BandTable.fromBacktest(report(Triple(30, 30, -10.0 to 10.0)), version, minSamples = 30)!!
        assertEquals(listOf(0, 30), table.anchors.map { it.minutes })
    }

    @Test
    fun missingHorizonStopsTheTable() {
        val rows = report(Triple(30, 40, -10.0 to 10.0), Triple(90, 40, -30.0 to 30.0))
        val table = BandTable.fromBacktest(rows, version)!!
        assertEquals(listOf(0, 30), table.anchors.map { it.minutes })
    }

    @Test
    fun nullWhenNothingQualifies() {
        assertNull(BandTable.fromBacktest(report(Triple(30, 29, -10.0 to 10.0)), version))
        assertNull(BandTable.fromBacktest(BacktestReport(0, 0, emptyMap()), version))
    }

    @Test
    fun theTableWorksInTheBaselineEngine() {
        val rows = report(Triple(30, 40, -10.0 to 12.0), Triple(60, 40, -25.0 to 30.0))
        val table = BandTable.fromBacktest(rows, version)!!
        val result = BaselineForecastEngine(table).forecast(baselineContext())
        assertEquals(ForecastHealth.OK, result.health)
        assertTrue(version in result.parameterVersions)
        val atThirty = result.points.first { it.timeMs == NOW_MS + 30 * MINUTE_MS }
        assertEquals(atThirty.mgDl - 12.0, atThirty.lowMgDl, 1e-9)
        assertEquals(atThirty.mgDl + 10.0, atThirty.highMgDl, 1e-9)
    }

    @Test
    fun aPredictionThatIsTooLowGetsABandAboveIt() {
        // errors are predicted minus actual: -80 and -20 mean the actual lay 20 to 80 mg/dL above the prediction
        val rows = report(Triple(30, 40, -50.0 to -10.0), Triple(60, 40, -80.0 to -20.0))
        val table = BandTable.fromBacktest(rows, version)!!
        assertEquals(BandAnchor(60, 0.0, 80.0), table.anchors.last())
    }
}
