package com.ddiary.ui.screen.composer

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.diary.AiAvailability
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.ui.barcode.MealBarcodeSupport
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.photo.MealPhotoThumbnailSource
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealBarcodeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val scanner = FakeBarcodeScanner()
    private val lookup = FakeBarcodeLookup()

    private fun show(scan: Boolean = true, photos: Boolean = true, barcode: Boolean = true): ComposerViewModel {
        scanner.available = scan
        val fakes = InsulinFakes().also {
            it.mealAi = MealAiSupport(FakeAiAccess(AiAvailability.Ready), FakeMealAiAnalysis())
            if (photos) {
                it.mealPhotos = MealPhotoSupport(
                    FakeMealPhotoStore(),
                    FakeMealPhotoCapture(),
                    MealPhotoThumbnailSource { null as ImageBitmap? },
                )
            }
            if (barcode) it.mealBarcode = MealBarcodeSupport(scanner, lookup, FakeBarcodeNoteStore(shown = true))
        }
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        composeRule.setContent { DdiaryTheme(darkTheme = false) { composerSheet(viewModel) } }
        composeRule.waitForIdle()
        return viewModel
    }

    private fun openSheet() {
        composeRule.onNodeWithContentDescription("Read nutrition label").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun theLabelSheetOffersBothRowsWithTheScanner() {
        show()

        openSheet()

        composeRule.onNodeWithText("Label").assertIsDisplayed()
        composeRule.onNodeWithText("Scan barcode").assertIsDisplayed()
        composeRule.onNodeWithText("Photo of the nutrition table").assertIsDisplayed()
    }

    @Test
    fun withoutPlayServicesTheScanRowIsAbsentAndThePhotoRowStays() {
        show(scan = false)

        openSheet()

        composeRule.onNodeWithText("Photo of the nutrition table").assertIsDisplayed()
        composeRule.onAllNodesWithText("Scan barcode").assertCountEquals(0)
    }

    @Test
    fun withoutAnyRowThereIsNoBarcodeButton() {
        show(scan = false, photos = false)

        composeRule.onAllNodesWithContentDescription("Read nutrition label").assertCountEquals(0)
    }

    @Test
    fun withoutBarcodeWiringThereIsNoBarcodeButton() {
        show(barcode = false)

        composeRule.onAllNodesWithContentDescription("Read nutrition label").assertCountEquals(0)
    }

    @Test
    fun aNotFoundProductShowsTheNoteWithThePhotoRow() {
        show()
        lookup.result = BarcodeLookupResult.NotFound
        openSheet()

        composeRule.onNodeWithText("Scan barcode").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(
            "Barcode $COLA_BARCODE not found in Open Food Facts. " +
                "Take a photo of the nutrition table or enter it yourself.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Photo of the nutrition table").assertIsDisplayed()
    }

    @Test
    fun aFoundProductShowsWithTheBarcodeBadgeAndNoApproximateMark() {
        show()
        openSheet()

        composeRule.onNodeWithText("Scan barcode").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("barcode", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("~", substring = true).assertCountEquals(0)
    }

    @Test
    fun aFoundBarcodeValueKeepsThePlainSaveLabel() {
        show()
        openSheet()

        composeRule.onNodeWithText("Scan barcode").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Save").assertIsDisplayed()
        composeRule.onAllNodesWithText("Checked, save").assertCountEquals(0)
    }
}
