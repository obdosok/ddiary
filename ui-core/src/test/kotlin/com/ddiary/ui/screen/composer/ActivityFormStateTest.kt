package com.ddiary.ui.screen.composer

import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActivityFormStateTest {
    @Test
    fun newFormHasTheSpecDefaultsAndStartsFinishedNow() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        val values = viewModel.activityState.values
        assertEquals(ActivityType.WALKING, values.type)
        assertEquals("30", values.durationText)
        assertNull(values.intensity)
        assertEquals("", values.note)
        assertEquals(ACTIVITY_NOW_MS - 30 * MINUTE_MS, viewModel.startMs)
        assertEquals(ComposerTab.ACTIVITY, viewModel.state.value.selectedTab)
        assertEquals(ActivityValidation.Valid(30), viewModel.activityForm.validationOf(viewModel.state.value))
        assertFalse(viewModel.activityState.differsFromOpening())
    }

    @Test
    fun everyTypeChipSelectsItsType() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        ActivityType.entries.forEach { type ->
            viewModel.activityForm.onTypeSelected(type)
            assertEquals(type, viewModel.activityState.values.type)
        }
    }

    @Test
    fun everyDurationChipSetsTheMinutesAndMovesTheStartToFinishedNow() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        listOf(15, 30, 45, 60, 90, 120).forEach { minutes ->
            viewModel.activityForm.onDurationChipSelected(minutes)
            assertEquals(minutes.toString(), viewModel.activityState.values.durationText)
            assertEquals(ACTIVITY_NOW_MS - minutes * MINUTE_MS, viewModel.startMs)
        }
    }

    @Test
    fun theMinutesFieldAcceptsOneToSevenHundredTwentyOnly() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        fun validationFor(text: String): ActivityValidation {
            viewModel.activityForm.onDurationTextChanged(text)
            return viewModel.activityForm.validationOf(viewModel.state.value)
        }
        assertEquals(ActivityValidation.DurationOutOfRange, validationFor("0"))
        assertEquals(ActivityValidation.Valid(1), validationFor("1"))
        assertEquals(ActivityValidation.Valid(720), validationFor("720"))
        assertEquals(ActivityValidation.DurationOutOfRange, validationFor("721"))
        assertEquals(ActivityValidation.DurationOutOfRange, validationFor(""))
    }

    @Test
    fun theMinutesFieldKeepsDigitsOnlyAndAtMostFourOfThem() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.activityForm.onDurationTextChanged("4a5-")
        assertEquals("45", viewModel.activityState.values.durationText)
        viewModel.activityForm.onDurationTextChanged("123456")
        assertEquals("1234", viewModel.activityState.values.durationText)
    }

    @Test
    fun anInvalidDurationLeavesTheStartWhereItWas() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.activityForm.onDurationTextChanged("0")
        assertEquals(ACTIVITY_NOW_MS - 30 * MINUTE_MS, viewModel.startMs)
    }

    @Test
    fun tappingTheSelectedIntensityClearsIt() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.LIGHT)
        assertEquals(ActivityIntensity.LIGHT, viewModel.activityState.values.intensity)
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.MODERATE)
        assertEquals(ActivityIntensity.MODERATE, viewModel.activityState.values.intensity)
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.MODERATE)
        assertNull(viewModel.activityState.values.intensity)
    }

    @Test
    fun theNoteIsLimitedToTwoHundredCharacters() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.activityForm.onNoteChanged("x".repeat(200))
        assertEquals(200, viewModel.activityState.values.note.length)
        viewModel.activityForm.onNoteChanged("y".repeat(201))
        assertEquals("y".repeat(200), viewModel.activityState.values.note)
    }

    @Test
    fun theEndMayTouchNowButNotPassIt() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.timeChip.onLaterClicked(10)
        viewModel.activityForm.onDurationTextChanged("20")
        assertEquals(ActivityValidation.Valid(20), viewModel.activityForm.validationOf(viewModel.state.value))
        viewModel.activityForm.onDurationTextChanged("21")
        assertIs<ActivityValidation.EndInFuture>(viewModel.activityForm.validationOf(viewModel.state.value))
    }

    @Test
    fun aChangedStartStaysWhenTheDurationChanges() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.timeChip.onEarlierClicked(10)
        val start = viewModel.startMs
        viewModel.activityForm.onDurationChipSelected(60)
        assertEquals(start, viewModel.startMs)
    }

    @Test
    fun nowReturnsTheStartToFinishedNow() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.timeChip.onEarlierClicked(10)
        viewModel.timeChip.onNowClicked()
        assertEquals(ACTIVITY_NOW_MS - 30 * MINUTE_MS, viewModel.startMs)
        assertFalse(viewModel.state.value.time.changed)
    }

    @Test
    fun leavingTheTabResetsAnUntouchedStartToNow() = runActivityTest {
        val viewModel = createActivityViewModel().openActivityTab()
        viewModel.onTabSelected(ComposerTab.GLUCOSE)
        assertEquals(ACTIVITY_NOW_MS, viewModel.startMs)
        assertFalse(viewModel.onDismissRequested())
    }

    @Test
    fun aChangedFormAsksBeforeDiscardingAndAnUntouchedOneCloses() = runActivityTest {
        val clean = createActivityViewModel().openActivityTab()
        assertFalse(clean.onDismissRequested())
        assertFalse(clean.state.value.isOpen)

        val changed = createActivityViewModel().openActivityTab()
        changed.activityForm.onNoteChanged("walk")
        assertTrue(changed.onDismissRequested())
        assertTrue(changed.state.value.discardDialogVisible)
        assertTrue(changed.state.value.isOpen)
    }

    @Test
    fun aChangedTypeIntensityOrDurationMakesTheFormDirty() = runActivityTest {
        val type = createActivityViewModel().openActivityTab()
        type.activityForm.onTypeSelected(ActivityType.RUNNING)
        assertTrue(type.activityState.differsFromOpening())
        val intensity = createActivityViewModel().openActivityTab()
        intensity.activityForm.onIntensitySelected(ActivityIntensity.LIGHT)
        assertTrue(intensity.activityState.differsFromOpening())
        val duration = createActivityViewModel().openActivityTab()
        duration.activityForm.onDurationChipSelected(45)
        assertTrue(duration.activityState.differsFromOpening())
    }
}
