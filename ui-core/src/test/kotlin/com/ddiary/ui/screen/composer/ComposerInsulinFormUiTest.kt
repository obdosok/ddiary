package com.ddiary.ui.screen.composer

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.diary.CustomInjectionSite
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.screen.manualglucose.FakeClock
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerInsulinFormUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aBasalEntryOpensPrefilledWithBasalInsulinDoseAndNow() {
        val viewModel = composeRule.showComposerSheet(
            createComposerViewModel().apply {
                onOpenedForBasal(LANTUS, InsulinUnits(14.0))
            },
        )
        composeRule.onNodeWithText("Basal").assertIsDisplayed()
        composeRule.onNodeWithText("Lantus").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Dose, units").assertTextContains("14")
        composeRule.onNodeWithText("Now").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cancel").performClick()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun rendersAndSavesABolusWithSiteAndSide() {
        val repository = FakeInsulinRepository()
        val viewModel = composeRule.showComposerSheet(
            createComposerViewModel(insulin = InsulinFakes(repository = repository)).apply { onOpened() },
        )
        composeRule.selectInsulinTab()

        composeRule.onNodeWithText("Fiasp").assertIsDisplayed()
        composeRule.enterInsulinDose("4")
        composeRule.onNodeWithText("Abdomen").performClick()
        composeRule.onNodeWithText("Left").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        val saved = repository.saved.single()
        assertEquals(4.0, saved.dose.units)
        assertEquals(InjectionSite.ABDOMEN, saved.injectionSite)
        assertEquals(InjectionSide.LEFT, saved.injectionSide)
        assertFalse(saved.isAirShot)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun aPossibleDuplicateShowsTheNeutralDialogAndDontSaveKeepsTheForm() {
        val repository = FakeInsulinRepository()
        repository.duplicate = existingInsulinRecord(FakeClock(0L))
        composeRule.showComposerSheet(
            createComposerViewModel(insulin = InsulinFakes(repository = repository)).apply { onOpened() },
        )
        composeRule.selectInsulinTab()

        composeRule.enterInsulinDose("4")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Looks like a repeat").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Bolus 4 U at ${localTime(13, 20)} is already recorded. Save another record?",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Don't save").performClick()
        assertTrue(repository.saved.isEmpty())
        composeRule.onNodeWithContentDescription("Cancel").assertIsDisplayed()

        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNode(hasText("Save") and hasAnyAncestor(hasAnyDescendant(hasText("Looks like a repeat"))))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun insulinControlsHaveLabelsContentDescriptionsAndTouchTargets() {
        composeRule.showComposerSheet()
        composeRule.selectInsulinTab()

        composeRule.onNodeWithContentDescription("Dose, units").assertExists()
        composeRule.onNodeWithText("Type").assertExists()
        composeRule.onNodeWithText("Injection site (optional)").assertExists()
        composeRule.onNodeWithText("Side").assertDoesNotExist()

        assertTouchTarget(composeRule.onNodeWithContentDescription("Dose, units"))
        listOf("Bolus", "Basal", "Fiasp", "Not set", "Abdomen", "Thigh", "Arm").forEach { label ->
            assertTouchTarget(composeRule.onNodeWithText(label))
        }
        composeRule.onNodeWithText("Abdomen").performClick()
        composeRule.onNodeWithText("Side").assertExists()
        assertTouchTarget(composeRule.onNodeWithText("Left"))
        assertTouchTarget(composeRule.onNodeWithText("Right"))
        composeRule.onNodeWithText("Save")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsEqualTo(56.dp)
    }

    @Test
    fun backOnTheDuplicateDialogSavesNothingAndKeepsTheForm() {
        val repository = FakeInsulinRepository()
        repository.duplicate = existingInsulinRecord(FakeClock(0L))
        val viewModel = composeRule.showComposerSheet(
            createComposerViewModel(insulin = InsulinFakes(repository = repository)).apply { onOpened() },
        )
        composeRule.selectInsulinTab()
        composeRule.enterInsulinDose("4")
        composeRule.onNodeWithText("Abdomen").performClick()
        composeRule.onNodeWithText("Left").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Looks like a repeat").assertIsDisplayed()

        composeRule.backOnTheLatestDialog()

        composeRule.onNodeWithText("Looks like a repeat").assertDoesNotExist()
        assertTrue(repository.saved.isEmpty())
        assertNull(viewModel.state.value.insulin.pendingDuplicate)
        assertEquals(InjectionSide.LEFT, viewModel.state.value.insulin.side)
        assertTrue(viewModel.state.value.isOpen)
        composeRule.onNodeWithContentDescription("Cancel").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).assertTextContains("4")
        composeRule.onNodeWithText("Abdomen").assertIsDisplayed()
        composeRule.onNodeWithText("Left").assertIsDisplayed()
    }

    @Test
    fun theChooseInsulinErrorShowsAtTheChipNotTheDoseField() {
        composeRule.showComposerSheet(
            createComposerViewModel(
                insulin = InsulinFakes(catalog = FakeInsulinCatalogRepository(emptyList())),
            ).apply { onOpened() },
        )
        composeRule.selectInsulinTab()
        composeRule.enterInsulinDose("4")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Choose an insulin.")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNode(hasText("…"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Choose an insulin."))
        composeRule.onNodeWithContentDescription("Dose, units")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    }

    @Test
    fun theInsulinPickerPicksAnotherInsulinAndBackKeepsTheSelection() {
        composeRule.showComposerSheet()
        composeRule.selectInsulinTab()
        composeRule.onNodeWithText("Humalog").assertDoesNotExist()

        composeRule.onNodeWithText("Fiasp").performClick()
        composeRule.onNodeWithText("Humalog").performClick()
        composeRule.onNodeWithText("Humalog").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp").assertDoesNotExist()

        composeRule.onNodeWithText("Humalog").performClick()
        composeRule.onNodeWithText("Fiasp").assertIsDisplayed()
        composeRule.backOnTheLatestDialog()

        composeRule.onNodeWithText("Fiasp").assertDoesNotExist()
        composeRule.onNodeWithText("Humalog").assertIsDisplayed()
    }

    @Test
    fun hiddenInsulinsAreNotOfferedInThePickerOrAsTheDefault() {
        val catalog = listOf(
            catalogEntry(FIASP, InsulinCategory.BOLUS).copy(isHidden = true),
            catalogEntry(HUMALOG, InsulinCategory.BOLUS),
            catalogEntry(LANTUS, InsulinCategory.BASAL),
        )
        composeRule.showComposerSheet(
            createComposerViewModel(
                insulin = InsulinFakes(catalog = FakeInsulinCatalogRepository(catalog)),
            ).apply { onOpened() },
        )
        composeRule.selectInsulinTab()

        composeRule.onNodeWithText("Humalog").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Fiasp").assertDoesNotExist()
        composeRule.backOnTheLatestDialog()
        composeRule.onNodeWithText("Humalog").assertIsDisplayed()
    }

    @Test
    fun theHiddenInsulinOfARecordBeingEditedStaysInThePicker() {
        val repository = FakeInsulinRepository()
        repository.emitDoses(listOf(existingInsulinRecord(FakeClock(0L))))
        val catalog = listOf(
            catalogEntry(FIASP, InsulinCategory.BOLUS).copy(isHidden = true),
            catalogEntry(HUMALOG, InsulinCategory.BOLUS),
        )
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(repository = repository, catalog = FakeInsulinCatalogRepository(catalog)),
        )
        viewModel.onEditOpened("existing-1")
        composeRule.showComposerSheet(viewModel)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Fiasp").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Humalog").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Fiasp").fetchSemanticsNodes().size >= 2)
        composeRule.backOnTheLatestDialog()
        composeRule.onNodeWithText("Fiasp").assertIsDisplayed()
    }

    @Test
    fun customSitesAppearAfterBuiltInsAndAreSavedWithTheirId() {
        val repository = FakeInsulinRepository()
        val sites = FakeSiteRepository().apply {
            emit(listOf(CustomInjectionSite("site-1", "Lipodystrophy zone")))
        }
        composeRule.showComposerSheet(
            createComposerViewModel(
                insulin = InsulinFakes(repository = repository, sites = sites),
            ).apply { onOpened() },
        )
        composeRule.selectInsulinTab()

        composeRule.onNodeWithText("Lipodystrophy zone").assertIsDisplayed().performClick()
        composeRule.enterInsulinDose("4")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        assertEquals(InjectionSite("site-1"), repository.saved.single().injectionSite)
    }

    @Test
    fun theHiddenSiteOfARecordBeingEditedStaysShownAndSelected() {
        val repository = FakeInsulinRepository()
        val hiddenSite = InjectionSite("site-hidden")
        repository.emitDoses(
            listOf(existingInsulinRecord(FakeClock(0L)).copy(injectionSite = hiddenSite)),
        )
        val sites = FakeSiteRepository().apply {
            emit(listOf(CustomInjectionSite("site-hidden", "Old zone", isHidden = true)))
        }
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(repository = repository, sites = sites),
        )
        viewModel.onEditOpened("existing-1")
        composeRule.showComposerSheet(viewModel)
        composeRule.waitUntil(5_000) {
            val state = viewModel.state.value
            state.editingRecordId == "existing-1" && state.insulin.customSites.isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Old zone").assertIsDisplayed().assertIsSelected()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h891dp")
    fun everyInjectionSiteChipIsVisibleAtATwoTimesFontScale() {
        // The sheet lives in its own dialog window, so the font scale must reach the resources.
        RuntimeEnvironment.setFontScale(2f)
        try {
            composeRule.showComposerSheet()
            composeRule.selectInsulinTab()
            val windowWidth = composeRule.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.size.width }

            listOf("Abdomen", "Thigh", "Arm", "Not set").forEach { label ->
                val node = composeRule.onNodeWithText(label).fetchSemanticsNode()
                assertTrue(
                    node.positionInRoot.x + node.size.width <= windowWidth,
                    "$label is cut off by the site chip row",
                )
            }
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun assertTouchTarget(node: SemanticsNodeInteraction) {
        node.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    private fun localTime(hour: Int, minute: Int): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(LocalDateTime.of(2026, 12, 14, hour, minute))
}
