package com.ddiary.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DdiaryDataColorsTest {
    @Test
    fun lightDataColoursMatchDesignSystemSection22() {
        val colors = DdiaryDataColors.forDarkTheme(darkTheme = false)
        assertColour(0xFF2B3036, colors.dataGlucose)
        assertColour(0xFF2B3036, colors.dataFingerstick)
        assertColour(0xFF257DE0, colors.dataInsulin)
        assertColour(0xFF00B894, colors.dataMeal)
        assertColour(0xFF9059AF, colors.dataActivity)
        assertColour(0xFF362BAD, colors.dataSleep)
    }

    @Test
    fun darkDataColoursMatchDesignSystemSection22() {
        val colors = DdiaryDataColors.forDarkTheme(darkTheme = true)
        assertColour(0xFFE6E8EA, colors.dataGlucose)
        assertColour(0xFFE6E8EA, colors.dataFingerstick)
        assertColour(0xFF338CED, colors.dataInsulin)
        assertColour(0xFF00A888, colors.dataMeal)
        assertColour(0xFF9E70BA, colors.dataActivity)
        assertColour(0xFF9DA6D5, colors.dataSleep)
    }

    @Test
    fun dataColoursExposeOnlyTheLevelATokens() {
        assertEquals(
            setOf("dataGlucose", "dataFingerstick", "dataInsulin", "dataMeal", "dataActivity", "dataSleep"),
            propertyNames(DdiaryDataColors::class.java),
        )
    }

    @Test
    fun dataActivityIsAGraphicalObjectContrastOnTheSurfaceInBothThemes() {
        listOf(false, true).forEach { darkTheme ->
            val surface = ddiaryColorScheme(darkTheme).surface
            val ratio = contrastRatio(DdiaryDataColors.forDarkTheme(darkTheme).dataActivity, surface)
            assertTrue(ratio >= MIN_GRAPHICAL_CONTRAST, "dataActivity on surface (dark=$darkTheme) is $ratio:1")
        }
    }

    @Test
    fun dataActivityStaysApartFromTheOtherDataColoursForEveryColourVision() {
        listOf(false, true).forEach { darkTheme ->
            val colors = DdiaryDataColors.forDarkTheme(darkTheme)
            val others = listOf(colors.dataGlucose, colors.dataInsulin, colors.dataMeal)
            ColourVision.entries.forEach { vision ->
                others.forEach { other ->
                    val distance = oklabDistance(colors.dataActivity, other, vision)
                    val otherHex = other.toArgb().toUInt().toString(HEX_RADIX)
                    assertTrue(
                        distance >= MIN_COLOUR_DISTANCE,
                        "dataActivity vs $otherHex (dark=$darkTheme, $vision) is $distance",
                    )
                }
            }
        }
    }

    @Test
    fun dataSleepIsAGraphicalObjectContrastOnTheSurfaceInBothThemes() {
        listOf(false, true).forEach { darkTheme ->
            val surface = ddiaryColorScheme(darkTheme).surface
            val ratio = contrastRatio(DdiaryDataColors.forDarkTheme(darkTheme).dataSleep, surface)
            assertTrue(ratio >= MIN_GRAPHICAL_CONTRAST, "dataSleep on surface (dark=$darkTheme) is $ratio:1")
        }
    }

    @Test
    fun dataSleepStaysApartFromTheOtherDataColoursForEveryColourVision() {
        listOf(false, true).forEach { darkTheme ->
            val colors = DdiaryDataColors.forDarkTheme(darkTheme)
            val others = listOf(colors.dataGlucose, colors.dataInsulin, colors.dataMeal, colors.dataActivity)
            ColourVision.entries.forEach { vision ->
                others.forEach { other ->
                    val distance = oklabDistance(colors.dataSleep, other, vision)
                    val otherHex = other.toArgb().toUInt().toString(HEX_RADIX)
                    assertTrue(
                        distance >= MIN_COLOUR_DISTANCE,
                        "dataSleep vs $otherHex (dark=$darkTheme, $vision) is $distance",
                    )
                }
            }
        }
    }

    @Test
    fun noLevelBTokenExistsInTheUiCoreTheme() {
        val levelBTokens = setOf("rangeLow", "rangeHigh", "rangeInTarget", "targetBand")
        val tokenTypes = listOf(
            DdiaryColors::class.java,
            DdiaryDataColors::class.java,
            DdiaryTypography::class.java,
            DdiaryDimensions::class.java,
        )
        val exposedNames = tokenTypes.flatMap(::propertyNames).toSet()
        assertEquals(emptySet(), exposedNames.intersect(levelBTokens))
    }

    private fun propertyNames(type: Class<*>): Set<String> =
        type.declaredFields
            .filterNot { field -> field.isSynthetic || Modifier.isStatic(field.modifiers) || field.name == "Companion" }
            .map { field -> field.name }
            .toSet()

    private fun assertColour(expectedArgb: Long, actual: Color) {
        assertEquals(expectedArgb.toInt(), actual.toArgb())
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private companion object {
        const val MIN_GRAPHICAL_CONTRAST = 3f
        const val MIN_COLOUR_DISTANCE = 8.0
        const val HEX_RADIX = 16
    }
}
