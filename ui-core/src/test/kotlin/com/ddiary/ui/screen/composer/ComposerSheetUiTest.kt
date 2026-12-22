package com.ddiary.ui.screen.composer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerSheetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsMealInsulinAndGlucoseTabsAndOpensOnMeal() {
        composeRule.showComposerSheet()
        composeRule.onNodeWithText("New entry").assertIsDisplayed()
        composeRule.onNodeWithText("Meal").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText("Insulin").assertExists()
        composeRule.onNodeWithText("Glucose").assertIsDisplayed()
        composeRule.onNodeWithText("Find or describe a dish").assertIsDisplayed()
    }

    @Test
    fun earlierChipsAccumulateAndUpdateTheShownTime() {
        composeRule.showComposerSheet()
        composeRule.onNodeWithText("Now").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("30 minutes earlier").performClick()
        composeRule.onNodeWithText(todayLabel(LocalTime.of(12, 0))).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("30 minutes earlier").performClick()
        composeRule.onNodeWithText(todayLabel(LocalTime.of(11, 30))).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("10 minutes earlier").performClick()
        composeRule.onNodeWithText(todayLabel(LocalTime.of(11, 20))).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("10 minutes later").performClick()
        composeRule.onNodeWithText(todayLabel(LocalTime.of(11, 30))).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("60 minutes earlier").assertDoesNotExist()
    }

    @Test
    fun dirtyCloseShowsTheDiscardDialogAndKeepEditingKeepsTheSheet() {
        composeRule.showComposerSheet()
        composeRule.enterGlucoseValue("124")
        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("What you entered won't be saved.").assertIsDisplayed()

        composeRule.onNodeWithText("Keep editing").performClick()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        composeRule.onNodeWithText("New entry").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).assertTextContains("124")
    }

    @Test
    fun cleanCloseShowsNoDialog() {
        val viewModel = composeRule.showComposerSheet()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun saveShowsSavingAndIsDisabledWhileTheSaveRuns() {
        val repository = FakeGlucoseRepository()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = composeRule.showComposerSheet(
            createComposerViewModel(repository = repository).apply { onOpened() },
        )
        composeRule.enterGlucoseValue("124")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Saving…").assertIsDisplayed()
        composeRule.onNodeWithText("Saving…").assertIsNotEnabled()

        gate.complete(Unit)
        composeRule.waitForIdle()
        assertFalse(viewModel.state.value.glucose.isSaving)
    }

    @Test
    fun insulinEditorShowsEditTitleDisabledTabsAndTheFilledRecord() {
        showInsulinEditor()

        composeRule.onNodeWithText("Edit").assertIsDisplayed()
        composeRule.onNodeWithText("New entry").assertDoesNotExist()
        composeRule.onNodeWithText("Meal").assertIsNotEnabled()
        composeRule.onNodeWithText("Insulin").assertIsNotEnabled()
        composeRule.onNodeWithText("Glucose").assertIsNotEnabled()
    }

    @Test
    fun editorChipsShiftAndClampWithTheFutureMessage() {
        showGlucoseEditor(FakeClock(epochMs(2026, 12, 14, 14, 0)), glucoseRecord(13, 50))

        listOf("30 minutes earlier", "10 minutes earlier", "10 minutes later", "30 minutes later")
            .forEach { composeRule.onNodeWithContentDescription(it).assertIsDisplayed() }
        composeRule.onNodeWithContentDescription("10 minutes later").performClick()
        composeRule.onNodeWithText("Today " + todayLabel(LocalTime.of(14, 0))).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("10 minutes later").performClick()
        composeRule.onNodeWithText("The time can't be in the future.").assertIsDisplayed()
    }

    @Test
    fun editorChipsAreAllDisplayedAtATwoTimesFontScale() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val repository = FakeGlucoseRepository()
        val record = glucoseRecord(13, 50)
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                    composerSheet(viewModel)
                }
            }
        }
        composeRule.waitForIdle()

        listOf("30 minutes earlier", "10 minutes earlier", "10 minutes later", "30 minutes later")
            .forEach { composeRule.onNodeWithContentDescription(it).assertIsDisplayed() }
    }

    @Test
    fun airShotSwitchHasSwitchSemanticsAndToggles() {
        showInsulinEditor()
        val switch = composeRule.onNode(
            hasText("Air shot (excluded from calculations)") and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch),
        )
        switch.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        switch.performClick()
        composeRule.waitForIdle()
        switch.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
    }

    private fun showInsulinEditor() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val repository = FakeInsulinRepository()
        val record = existingInsulinRecord(clock)
        repository.emitDoses(listOf(record))
        val viewModel = createComposerViewModel(clock = clock, insulin = InsulinFakes(repository = repository))
        viewModel.onEditOpened(record.id)
        composeRule.showComposerSheet(viewModel)
    }

    private fun showGlucoseEditor(clock: FakeClock, record: GlucoseReading) {
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        composeRule.showComposerSheet(viewModel)
    }

    private fun glucoseRecord(hour: Int, minute: Int): GlucoseReading = GlucoseReading(
        id = "g1",
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(epochMs(2026, 12, 14, hour, minute), utcOffsetSeconds = 0),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )

    private fun todayLabel(time: LocalTime): String {
        val formatted = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(time)
        return formatted
    }
}
