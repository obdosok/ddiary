package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BasalScheduleScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun frequencyChipsSwitchTheFieldsAndOffIsValid() {
        val viewModel = showSchedule()
        composeRule.onNodeWithText("Off").assertIsSelected()
        composeRule.onNodeWithText("1× a day").assertIsDisplayed()
        composeRule.onNodeWithText("2× a day").assertIsDisplayed()
        composeRule.onNodeWithText("Time of dose 1").assertDoesNotExist()
        composeRule.onNodeWithText("Standard dose").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsEnabled()

        composeRule.onNodeWithText("1× a day").performClick()
        composeRule.waitForIdle()
        assertEquals(BasalFrequency.ONCE, viewModel.state.value.frequency)
        composeRule.onNodeWithText("Time of dose 1").assertIsDisplayed()
        composeRule.onNodeWithText("Time of dose 2").assertDoesNotExist()
        composeRule.onNodeWithText("Standard dose").assertIsDisplayed()
        composeRule.onNodeWithText("Lantus").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        composeRule.onNodeWithText("2× a day").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Time of dose 2").assertIsDisplayed()
        composeRule.onAllNodesWithText("Standard dose").assertCountEquals(2)

        composeRule.onNodeWithText("Off").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Time of dose 1").assertDoesNotExist()
        composeRule.onNodeWithText("Standard dose").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun doseErrorsAreShownLiveAndSaveStaysDisabledUntilTheFormIsValid() {
        val viewModel = showSchedule()
        composeRule.onNodeWithText("1× a day").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter a dose.").assertIsDisplayed()

        composeRule.onNode(hasSetTextAction()).performTextInput("abc")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter a number.").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        composeRule.onNode(hasSetTextAction()).performTextReplacement("0")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter a value greater than 0.").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        composeRule.onNode(hasSetTextAction()).performTextReplacement("13,75")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter a value greater than 0.").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
        assertTrue(!viewModel.state.value.isValid)
    }

    @Test
    fun timePickerOkSetsAndCancelKeepsAndTwoTimesTooCloseShowsTheError() {
        val viewModel = showSchedule()
        composeRule.onNodeWithText("2× a day").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("14")
        composeRule.onAllNodes(hasSetTextAction())[1].performTextInput("10")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        composeRule.onNodeWithText("Time of dose 1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(null, viewModel.state.value.firstTime)
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        composeRule.onNodeWithText("Time of dose 2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OK").performClick()
        composeRule.waitForIdle()
        assertEquals(LocalTime.MIDNIGHT, viewModel.state.value.secondTime)

        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(23, 30))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Time of dose 2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OK").performClick()
        composeRule.waitForIdle()
        assertEquals(LocalTime.of(23, 30), viewModel.state.value.firstTime)
        assertEquals(LocalTime.MIDNIGHT, viewModel.state.value.secondTime)
        composeRule.onNodeWithText("Leave at least 2 hours between the doses.").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        viewModel.onDoseTimeClicked(2)
        viewModel.onDoseTimeSelected(LocalTime.of(2, 0))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Leave at least 2 hours between the doses.").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun insulinChipOpensOnlyBasalInsulinsAndSelectsOne() {
        val viewModel = showSchedule()
        composeRule.onNodeWithText("1× a day").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Lantus").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tresiba").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp").assertDoesNotExist()

        composeRule.onNodeWithText("Tresiba").performClick()
        composeRule.waitForIdle()
        assertEquals("tresiba", viewModel.state.value.insulinId)
        composeRule.onNodeWithText("Tresiba").assertIsDisplayed()
    }

    @Test
    fun aHiddenCurrentInsulinShowsItsNameOnTheChip() {
        val catalog = CatalogFakeRepository(
            listOf(
                catalogEntry("lantus", "Lantus", InsulinCategory.BASAL),
                catalogEntry("hidden", "Hidden basal", InsulinCategory.BASAL, isBuiltIn = false)
                    .copy(isHidden = true),
            ),
        )
        val schedule = BasalSchedule("hidden", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0))))
        showSchedule(
            createBasalScheduleViewModel(
                scheduleRepository = BasalScheduleFakeRepository(schedule),
                catalogRepository = catalog,
            ),
        )

        composeRule.onNodeWithText("Hidden basal").assertIsDisplayed()
    }

    @Test
    fun aStorageFailureKeepsTheFormAndShowsTheBanner() {
        val repository = BasalScheduleFakeRepository()
        val viewModel = showSchedule(createBasalScheduleViewModel(scheduleRepository = repository))
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "13.75")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        repository.failure = IllegalStateException("disk full")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Couldn't save. Your entry is still here.").assertIsDisplayed()
        assertEquals("13.75", viewModel.state.value.firstDoseText)
        assertEquals(LocalTime.of(15, 0), viewModel.state.value.firstTime)
    }

    @Test
    fun leavingWithUnsavedChangesShowsTheDiscardDialog() {
        val viewModel = showSchedule()
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "14")
        assertTrue(viewModel.onBackRequested())
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("What you entered won't be saved.").assertIsDisplayed()
        composeRule.onNodeWithText("Keep editing").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()

        assertTrue(viewModel.onBackRequested())
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForIdle()
        assertEquals(BasalFrequency.OFF, viewModel.state.value.frequency)
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
    }

    private fun showSchedule(
        viewModel: BasalScheduleViewModel = createBasalScheduleViewModel(),
    ): BasalScheduleViewModel {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                basalScheduleScreen(viewModel = viewModel, contentPadding = PaddingValues())
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000L) {
            val state = viewModel.state.value
            state.isLoaded && (state.insulinId != null || state.basalInsulins.isEmpty())
        }
        composeRule.waitForIdle()
        assertNotNull(viewModel.state.value.insulinId)
        return viewModel
    }
}
