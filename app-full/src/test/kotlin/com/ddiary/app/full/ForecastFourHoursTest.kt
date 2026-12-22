package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.forecast.BaselineForecastEngine
import com.ddiary.model.BolusDose
import com.ddiary.model.DefaultInsulinCurves
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelVersion
import com.ddiary.model.ParameterOrigin
import com.ddiary.model.ParameterValue
import com.ddiary.ui.full.forecast.ForecastUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

/** The live and the simulated forecast reach 4 h with the one engine and the population band table (T10.83). */
class ForecastFourHoursTest {
    private val clock = object : Clock {
        override fun nowUtcEpochMs() = NOW

        override fun currentUtcOffsetSeconds() = 0
    }

    private fun provider() = ForecastProvider(
        changes = flowOf(),
        sources = ForecastSources(
            readingsBetween = { _, _ -> flowOf((0..12).map { reading(60L - it * 5L, 250.0) }) },
            snapshotAt = { _, _ -> snapshot() },
        ),
        engine = BaselineForecastEngine(),
        clock = clock,
        failures = AlertFailureLog(
            logger = object : Logger {
                override fun log(record: LogRecord) = Unit
            },
            clock = clock,
            ids = object : IdGenerator {
                override fun nextId() = "trace"
            },
        ),
    )

    @Test
    fun theLiveAndTheSimulatedLineReachFourHoursAndTheBandKeepsWidening() = runBlocking {
        val provider = provider()
        provider.run()

        val live = (provider.forecast.value.toForecastUiState() as ForecastUiState.Success)
        val simulated = assertNotNull(provider.whatIfSimulator().simulate(1.0))

        for (state in listOf(live, simulated)) {
            assertEquals(NOW + 240 * MINUTE, state.points.last().timeMs)
            assertEquals(120, state.lowConfidenceFromMinutes)
            val widths = state.points.map { it.highMgDl - it.lowMgDl }
            assertTrue(widths.zipWithNext().all { (a, b) -> b >= a }, "the band never narrows")
            assertTrue(widths.last() > widths[widths.size / 2], "the band keeps widening past 120 min")
        }
    }

    private fun snapshot() = ModelSnapshot(
        NOW,
        ModelParameterSet(parameter(40.0, "isf-test"), parameter(3.0, "kcarb-test")),
        { DefaultInsulinCurves.forCatalogId("novorapid", InsulinCategory.BOLUS) },
        listOf(BolusDose(NOW - 90 * MINUTE, 1.0, "novorapid")),
        0.0,
        0.0,
    )

    private fun parameter(value: Double, id: String) =
        ParameterValue(value, ParameterOrigin.MANUAL, ModelVersion(id, 1))

    private fun reading(ageMin: Long, mgDl: Double) = GlucoseReading(
        id = "r$ageMin",
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(NOW - ageMin * MINUTE, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = NOW,
    )

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val MINUTE = 60_000L
    }
}
