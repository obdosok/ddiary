package com.ddiary.app.full

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.forecast.ForecastBasis
import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastPoint
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.InsulinCurveOrigin
import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind
import com.ddiary.insights.AlertParams
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.ui.full.home.WatchForecast
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking

class WatchLevelFSourcesTest {
    private val state = MutableStateFlow<ForecastState>(ForecastState.Loading)
    private val hypo = HypoAlertState()
    private var iob: () -> Double = { 1.24 }
    private var snapshotCalls = 0
    private val offsets = mutableListOf<Int>()

    private val sources = WatchLevelFSources(
        forecast = state,
        snapshotAt = { time, offset ->
            snapshotCalls++
            offsets += offset
            ModelSnapshot(time, ModelParameterSet(null, null), { error("unused") }, emptyList(), iob(), 0.0)
        },
        hypoAlert = hypo,
        hintText = { "in 1 h ~${it.value} (${it.low}–${it.high})" },
    )

    private fun values(ageMin: Long? = 2, unit: DisplayUnit = DisplayUnit.MG_DL) =
        runBlocking { sources.values(NOW, 3600, ageMin?.let { NOW - it * MINUTE }, unit) }

    private fun result(health: ForecastHealth = ForecastHealth.OK, points: List<ForecastPoint> = hour()) =
        ForecastResult(
            points = if (health == ForecastHealth.OK) points else emptyList(),
            modelId = "m",
            modelVersion = 1,
            parameterVersions = emptyList(),
            health = health,
            lowConfidenceFromMinutes = null,
            basis = ForecastBasis(InsulinCurveOrigin.DEFAULT, null),
        )

    private fun hour() = (5L..60L step 5L).map { ForecastPoint(NOW + it * MINUTE, 140.0, 110.0, 170.0) }

    @Test
    fun okForecastWithAFreshReadingGivesLinesEndAndHint() {
        state.value = ForecastState.Ready(result())
        val values = values()
        assertEquals(listOf("predict", "predLo", "predHi"), values.forecast.lines.map { it.name })
        assertEquals(NOW + 60 * MINUTE, values.forecast.endMs)
        assertEquals("in 1 h ~140 (110–170)", values.hint)
    }

    @Test
    fun hintFollowsTheDisplayUnit() {
        state.value = ForecastState.Ready(result())
        assertEquals("in 1 h ~7.8 (6.1–9.4)", values(unit = DisplayUnit.MMOL_L).hint)
    }

    @Test
    fun loadingFailedAndNotOkResultsGiveNoForecast() {
        for (s in listOf(
            ForecastState.Loading,
            ForecastState.Failed,
            ForecastState.Ready(result(ForecastHealth.STALE)),
            ForecastState.Ready(result(ForecastHealth.INSUFFICIENT_DATA)),
        )) {
            state.value = s
            assertEquals(WatchForecast.NONE, values().forecast)
            assertNull(values().hint)
        }
    }

    @Test
    fun aStaleOrMissingReadingGivesNoForecast() {
        state.value = ForecastState.Ready(result())
        assertNull(values(ageMin = 16).hint)
        assertEquals(WatchForecast.NONE, values(ageMin = null).forecast)
    }

    @Test
    fun iobIsReadPerRequestAtNowWithTheOffsetAndIgnoresFreshness() {
        assertEquals("1.2u", values(ageMin = 60).predictIob)
        assertEquals("1.2u", values(ageMin = null).predictIob)
        assertEquals(2, snapshotCalls)
        assertEquals(listOf(3600, 3600), offsets)
    }

    @Test
    fun aFailedSnapshotOmitsOnlyTheIob() {
        state.value = ForecastState.Ready(result())
        iob = { error("snapshot failed") }
        val values = values()
        assertNull(values.predictIob)
        assertNotNull(values.hint)
    }

    @Test
    fun cancellationAndErrorsFromTheSnapshotPropagate() {
        iob = { throw CancellationException("stop") }
        assertFailsWith<CancellationException> { values() }
        iob = { throw OutOfMemoryError() }
        assertFailsWith<OutOfMemoryError> { values() }
    }

    @Test
    fun hypoAlertFollowsTheStateHolderIndependentOfTheReading() {
        assertEquals(false, values().hypoAlert)
        hypo.onDelivered(AlertCommand.Post(AlertKind.LOW, AlertParams.NoData(1L, 1L), 1L))
        assertEquals(true, values().hypoAlert)
        assertEquals(true, values(ageMin = null).hypoAlert)
        hypo.onAcknowledged(AlertKind.LOW, 1L)
        assertEquals(false, values().hypoAlert)
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val MINUTE = 60_000L
    }
}
