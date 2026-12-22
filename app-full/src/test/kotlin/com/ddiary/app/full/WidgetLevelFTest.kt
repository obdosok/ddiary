package com.ddiary.app.full

import com.ddiary.diary.DataChange
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.forecast.ForecastBasis
import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastPoint
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.InsulinCurveOrigin
import com.ddiary.model.BolusDose
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.platform.widget.WidgetExtension
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.widget.WidgetLevelFLabels
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class WidgetLevelFTest {
    private val labels = WidgetLevelFLabels(
        iobTemplate = "IOB %1\$s",
        cobTemplate = "COB %1\$s",
        lastBolusTemplate = "%1\$s U · %2\$s",
        forecastCaption = "Forecast · a picture, not advice",
        forecastCaptionShort = "Forecast, not advice",
        display = ReadingSummaryDisplay(
            ManualGlucoseDisplay(DisplayUnit.MG_DL, GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L"))),
            "%1\$d min", "%1\$d h", "%1\$d h %2\$d min",
        ),
        locale = Locale.US,
    )

    private fun result(health: ForecastHealth = ForecastHealth.OK, vararg minutesAhead: Long) = ForecastResult(
        points = if (health == ForecastHealth.OK) {
            minutesAhead.map { ForecastPoint(NOW + it * MINUTE, 120.0, 100.0, 140.0) }
        } else {
            emptyList()
        },
        modelId = "baseline-physiological",
        modelVersion = 1,
        parameterVersions = emptyList(),
        health = health,
        lowConfidenceFromMinutes = null,
        basis = ForecastBasis(InsulinCurveOrigin.DEFAULT, null),
    )

    private fun snapshot(iob: Double, vararg doses: BolusDose) =
        ModelSnapshot(NOW, ModelParameterSet(null, null), { error("unused") }, doses.toList(), iob, 23.6)

    private fun inputs(
        forecast: ForecastState = ForecastState.Ready(result(ForecastHealth.OK, 5, 30, 60)),
        snapshotAt: suspend (Long, Int) -> ModelSnapshot = { _, _ ->
            snapshot(1.24, BolusDose(NOW - 35 * MINUTE, 4.0, "r"))
        },
    ) = WidgetLevelFInputs({ forecast }, snapshotAt, { NOW }, { 0 })

    private fun extend(inputs: WidgetLevelFInputs) =
        runBlocking { withWidgetLevelF(WidgetExtension.EMPTY, inputs, labels) }

    @Test
    fun anOkForecastAndTheInsulinLineFillTheExtension() {
        val extension = extend(inputs())

        assertEquals("IOB 1.2 · COB 24 · 4 U · 35 min", extension.extraText)
        assertEquals(3, extension.forecast!!.points.size)
        assertEquals("Forecast, not advice", extension.forecast!!.shortCaption)
    }

    @Test
    fun loadingFailedStaleAndInsufficientStatesHaveNoForecast() {
        for (state in listOf(
            ForecastState.Loading,
            ForecastState.Failed,
            ForecastState.Ready(result(ForecastHealth.STALE)),
            ForecastState.Ready(result(ForecastHealth.INSUFFICIENT_DATA)),
        )) {
            assertNull(extend(inputs(forecast = state)).forecast)
        }
    }

    @Test
    fun fewerThanTwoPointsInTheNextHourMeanNoForecast() {
        assertNull(extend(inputs(forecast = ForecastState.Ready(result(ForecastHealth.OK, 5, 90)))).forecast)
    }

    @Test
    fun aFailedSnapshotGivesDashesAndTheForecastStays() {
        val extension = extend(inputs(snapshotAt = { _, _ -> error("boom") }))

        assertEquals("IOB — · COB —", extension.extraText)
        assertNotNull(extension.forecast)
    }

    @Test
    fun cancellationAndErrorsAreNeverCaught() {
        val cancelled = inputs(snapshotAt = { _, _ -> throw CancellationException() })
        val broken = inputs(snapshotAt = { _, _ -> throw OutOfMemoryError() })

        assertFailsWith<CancellationException> { extend(cancelled) }
        assertFailsWith<OutOfMemoryError> { extend(broken) }
    }

    @Test
    fun aNewForecastResultOrAnInsulinOrMealChangeTriggersARefreshButOtherChangesDoNot() = runBlocking {
        val forecast = MutableStateFlow<ForecastState>(ForecastState.Loading)
        val changes = MutableSharedFlow<DataChange>(extraBufferCapacity = 4)
        val seen = mutableListOf<Unit>()
        val collector = launch(Dispatchers.Unconfined) {
            widgetLevelFTriggers(forecast, changes).collect { seen += it }
        }
        forecast.value = ForecastState.Ready(result(ForecastHealth.OK, 5, 10))
        forecast.value = ForecastState.Ready(result(ForecastHealth.OK, 5, 10))
        changes.emit(DataChange.GLUCOSE)
        changes.emit(DataChange.INSULIN)
        changes.emit(DataChange.MEAL)
        collector.cancel()

        assertEquals(4, seen.size)
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val MINUTE = 60_000L
    }
}
