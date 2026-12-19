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
import androidx.compose.ui.test.performScrollTo
import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.photo.MealPhotoThumbnailSource
import com.ddiary.ui.photo.PhotoSource
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealPhotoUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val files = FakeMealPhotoStore()
    private val capture = FakeMealPhotoCapture()

    private fun show(
        ai: AiAvailability = AiAvailability.NotSetUp,
        analysis: FakeMealAiAnalysis = FakeMealAiAnalysis(),
    ): ComposerViewModel {
        val fakes = InsulinFakes().also {
            it.mealAi = MealAiSupport(FakeAiAccess(ai), analysis)
            it.mealPhotos = MealPhotoSupport(files, capture, MealPhotoThumbnailSource { null as ImageBitmap? })
        }
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        composeRule.setContent { DdiaryTheme(darkTheme = false) { composerSheet(viewModel) } }
        composeRule.waitForIdle()
        return viewModel
    }

    private fun addPhoto(viewModel: ComposerViewModel) {
        viewModel.mealForm.onPhotoPicked(PhotoSource("content://picked", false))
        composeRule.waitForIdle()
    }

    @Test
    fun theCameraButtonIsOfferedNextToTheMealField() {
        show()

        composeRule.onNodeWithContentDescription("Photograph the meal").assertIsDisplayed()
    }

    @Test
    fun thumbnailsHeadTheFormWithRemoveAndAddPhotoWhileUnderThree() {
        val viewModel = show()

        addPhoto(viewModel)
        addPhoto(viewModel)

        composeRule.onNodeWithContentDescription("Meal photo 1").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Meal photo 2").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Remove photo").assertCountEquals(2)
        composeRule.onNodeWithText("Add photo 3/3").assertIsDisplayed()

        addPhoto(viewModel)

        composeRule.onAllNodesWithContentDescription("Remove photo").assertCountEquals(3)
        composeRule.onAllNodesWithText("Add photo", substring = true).assertCountEquals(0)
    }

    @Test
    fun removePhotoDropsTheThumbnail() {
        val viewModel = show()
        addPhoto(viewModel)

        composeRule.onNodeWithContentDescription("Remove photo").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(0, viewModel.state.value.meal.photos.size)
        composeRule.onAllNodesWithContentDescription("Meal photo 1").assertCountEquals(0)
    }

    @Test
    fun aPhotoWithAiNotReadyOffersTheParseRowForLater() {
        val viewModel = show()

        addPhoto(viewModel)

        composeRule.onNodeWithText("Parse the photo with AI").assertIsDisplayed()
        composeRule.onNodeWithText("1 photo · you get a draft, nothing is saved without you").assertIsDisplayed()
    }

    @Test
    fun aLabelPhotoValueKeepsThePlainCarbsAndSaveReadsCheckedSave() {
        val analysis = FakeMealAiAnalysis().also { it.responder = { respond(listOf(labelComponent())) } }
        val viewModel = show(ai = AiAvailability.Ready, analysis = analysis)

        viewModel.mealForm.onLabelPhotoPicked(PhotoSource("content://label", true))
        composeRule.waitForIdle()

        composeRule.onNodeWithText("label", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Checked, save").assertIsDisplayed()
        composeRule.onAllNodesWithText("AI estimate", substring = true).assertCountEquals(0)
    }

    private fun labelComponent() = MealComponent(
        name = "Muesli",
        naturalUnit = NaturalUnit.G,
        unitCount = 100.0,
        macrosPerUnit = Macronutrients(carbsGrams = 0.6, proteinGrams = 0.1, fatGrams = 0.07),
        macroSource = MacroSource.LABEL,
    )
}
