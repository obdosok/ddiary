package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerShowOnChartTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun newRecordHasNoShowOnChartChip() {
        val viewModel = createComposerViewModel().apply { onOpened() }
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                composerSheet(viewModel, onShowOnChart = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("On chart").assertDoesNotExist()
    }

    @Test
    fun glucoseEditorShowsTheChipAndReturnsTheRecordTimeWithItsStoredOffset() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), utcOffsetSeconds = 7_200)
        val record = glucoseRecord(eventTime)
        val repository = FakeGlucoseRepository().apply { emit(listOf(record)) }
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        assertShowOnChart(viewModel, expected = eventTime)
    }

    @Test
    fun insulinEditorShowsTheChipAndReturnsTheRecordTimeWithItsStoredOffset() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val eventTime = EventTime(epochMs(2026, 12, 14, 9, 15), utcOffsetSeconds = -18_000)
        val record = insulinRecord(eventTime)
        val repository = FakeInsulinRepository().apply { emitDoses(listOf(record)) }
        val viewModel = createComposerViewModel(clock = clock, insulin = InsulinFakes(repository = repository))
        viewModel.onEditOpened(record.id)
        assertShowOnChart(viewModel, expected = eventTime)
    }

    @Test
    fun dirtyEditorAsksBeforeShowOnChartAndDiscardReturnsTheTime() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), utcOffsetSeconds = 7_200)
        val record = glucoseRecord(eventTime)
        val repository = FakeGlucoseRepository().apply { emit(listOf(record)) }
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        var target: EventTime? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                composerSheet(viewModel, onShowOnChart = { target = it })
            }
        }
        composeRule.waitUntil(5_000L) { viewModel.state.value.editingRecordId != null }
        composeRule.waitForIdle()
        viewModel.glucoseForm.onValueChanged("130")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("On chart").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        assertNull(target)
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForIdle()

        assertEquals(eventTime, target)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun activityEditorShowsTheSameActionsAndReturnsTheSessionStart() {
        val session = activitySession()
        val repository = FakeComposerActivityRepository().apply { sessions[session.id] = session }
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        assertShowOnChart(viewModel, expected = session.start)
    }

    private fun assertShowOnChart(viewModel: ComposerViewModel, expected: EventTime) {
        var target: EventTime? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                composerSheet(viewModel, onShowOnChart = { target = it })
            }
        }
        composeRule.waitUntil(5_000L) { viewModel.state.value.editingRecordId != null }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Edit").assertIsDisplayed()
        composeRule.onNodeWithText("On chart")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        // One "On chart" under the form and the bin left of Save, no chips above (UI spec 0013 "Editor actions").
        val delete = composeRule.onNodeWithContentDescription("Delete").assertHeightIsAtLeast(48.dp)
        val save = composeRule.onNodeWithText("Save").fetchSemanticsNode().positionInRoot
        val bin = delete.fetchSemanticsNode().positionInRoot
        val chart = composeRule.onNodeWithText("On chart").fetchSemanticsNode().positionInRoot
        assertTrue(bin.x < save.x)
        assertTrue(chart.y < save.y)
        val time = composeRule.onNodeWithContentDescription("10 minutes earlier").fetchSemanticsNode()
        assertTrue(time.positionInRoot.y < chart.y)
        composeRule.onAllNodesWithText("Delete").assertCountEquals(0)
        composeRule.onAllNodesWithText("Today", substring = true).assertCountEquals(0)
        composeRule.onNodeWithText("On chart").performClick()
        composeRule.waitForIdle()
        assertEquals(expected.utcEpochMs, target?.utcEpochMs)
        assertEquals(expected.utcOffsetSeconds, target?.utcOffsetSeconds)
        assertFalse(viewModel.state.value.isOpen)
    }

    private fun glucoseRecord(eventTime: EventTime): GlucoseReading = GlucoseReading(
        id = "g1",
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = eventTime,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )

    private fun insulinRecord(eventTime: EventTime): InsulinRecord = InsulinRecord(
        id = "i1",
        insulinId = FIASP,
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = eventTime,
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )
}
