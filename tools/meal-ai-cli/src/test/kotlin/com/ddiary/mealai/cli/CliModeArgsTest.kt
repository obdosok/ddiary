package com.ddiary.mealai.cli

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.mealai.MealAnalysisMode
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CliModeArgsTest {
    @Test
    fun imageIsRepeatableUpToThreeAndLabelTakesExactlyOne() {
        val two = CliConfigParser.parseArgs(arrayOf("--image", "a.jpg", "--image", "b.jpg"))
        assertNull(two.error)
        assertEquals(listOf("a.jpg", "b.jpg"), two.imagePaths)

        val four = CliConfigParser.parseArgs(arrayOf("--image", "a", "--image", "b", "--image", "c", "--image", "d"))
        assertNotNull(four.error)

        val labelTwo = CliConfigParser.parseArgs(arrayOf("--image", "a", "--image", "b", "--mode", "label"))
        assertNotNull(labelTwo.error)
    }

    @Test
    fun parsesLabelModeAndRefinementFlags() {
        val label = CliConfigParser.parseArgs(arrayOf("--image", "label.jpg", "--mode", "label"))
        assertNull(label.error)
        assertEquals(MealAnalysisMode.LABEL, label.mode)

        val refine = CliConfigParser.parseArgs(
            arrayOf(
                "--text", "pasta", "--previous-draft-file", "d.json",
                "--clarify", "200 g", "--save-draft-file", "n.json",
            ),
        )
        assertNull(refine.error)
        assertEquals("d.json", refine.previousDraftFile)
        assertEquals("200 g", refine.clarification)
        assertEquals("n.json", refine.saveDraftFile)
    }

    @Test
    fun rejectsInvalidModeAndHalfRefinementAndLabelWithoutImage() {
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--text", "x", "--mode", "dish")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--text", "x", "--clarify", "more")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--text", "x", "--previous-draft-file", "d.json")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--text", "x", "--mode", "label")).error)
    }

    @Test
    fun draftFileRoundTripsComponents() {
        val file = Files.createTempFile("draft", ".json")
        try {
            val components = listOf(MealComponent("Pasta", NaturalUnit.G, 150.0, Macronutrients(0.3, 0.05, 0.01)))
            DraftFile.write(file.toString(), components)
            assertEquals(components, DraftFile.read(file.toString()))
        } finally {
            Files.deleteIfExists(file)
        }
    }
}
