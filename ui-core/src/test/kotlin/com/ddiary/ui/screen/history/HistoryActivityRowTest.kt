package com.ddiary.ui.screen.history

import com.ddiary.diary.HistoryRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import com.ddiary.ui.component.TimelineRecordKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryActivityRowTest {
    private val start = historyEpochMs(2026, 12, 14, 8, 0)

    private fun at(hour: Int, minute: Int): String =
        historyDisplay().insulinFormatter.formatTime(EventTime(historyEpochMs(2026, 12, 14, hour, minute), 0))

    @Test
    fun manualSessionShowsTypeRangeDurationAndIntensity() {
        val session = historyActivity("run", start, intensity = ActivityIntensity.MODERATE)
            .let { it.copy(endUtcMs = it.start.utcEpochMs + 45 * 60_000L) }

        val row = mapActivityRow(HistoryRecord.Activity(session), historyDisplay())

        assertEquals("run", row.id)
        assertEquals(TimelineRecordKind.ACTIVITY, row.kind)
        assertEquals("Running", row.title)
        assertEquals("45 min · Moderate", row.subtitle)
        assertEquals("${at(8, 0)}–${at(8, 45)}", row.eventTimeText)
        assertTrue(row.activity!!.isManual)
    }

    @Test
    fun intensityIsOmittedWhenNotSet() {
        val row = mapActivityRow(HistoryRecord.Activity(historyActivity("walk", start)), historyDisplay())

        assertEquals("30 min", row.subtitle)
    }

    @Test
    fun importedSessionNamesItsSourceAndIsNotManual() {
        val session = historyActivity(
            "hc", start, source = SourceId.HEALTH_CONNECT, intensity = ActivityIntensity.LIGHT,
        )

        val row = mapActivityRow(HistoryRecord.Activity(session), historyDisplay())

        assertEquals("30 min · Light · Health Connect", row.subtitle)
        assertFalse(row.activity!!.isManual)
        assertEquals(
            listOf("Running", "${at(8, 0)} to ${at(8, 30)}", "30 min", "Intensity: Light", "Source: Health Connect"),
            row.activity.detailLines,
        )
    }

    @Test
    fun detailsOmitTheIntensityLineWhenNotSet() {
        val row = mapActivityRow(HistoryRecord.Activity(historyActivity("x", start)), historyDisplay())

        assertEquals(
            listOf("Running", "${at(8, 0)} to ${at(8, 30)}", "30 min", "Source: Manual"),
            row.activity!!.detailLines,
        )
    }

    @Test
    fun viewModelListsSessionsBetweenOtherRecordsNewestFirstAndHidesNothingElse() = runHistoryTest {
        val fakes = HistoryFakes()
        fakes.glucose.emit(listOf(historyGlucose("g", historyEpochMs(2026, 12, 14, 9, 0))))
        fakes.activity.emit(historyActivity("run", historyEpochMs(2026, 12, 14, 8, 0), type = ActivityType.RUNNING))
        fakes.glucose.emit(
            listOf(
                historyGlucose("g", historyEpochMs(2026, 12, 14, 9, 0)),
                historyGlucose("g-early", historyEpochMs(2026, 12, 14, 7, 0)),
            ),
        )
        val viewModel = createHistoryViewModel(fakes)

        advanceUntilIdle()

        val rows = viewModel.state.value.days.single().rows
        assertEquals(listOf("g", "run", "g-early"), rows.map { it.id })
        assertNotNull(rows[1].activity)
    }
}
