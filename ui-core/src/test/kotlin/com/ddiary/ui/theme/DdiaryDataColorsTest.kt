package com.ddiary.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals

class DdiaryDataColorsTest {
    @Test
    fun lightDataColoursMatchDesignSystemSection22() {
        val colors = DdiaryDataColors.forDarkTheme(darkTheme = false)
        assertColour(0xFF2B3036, colors.dataGlucose)
        assertColour(0xFF2B3036, colors.dataFingerstick)
        assertColour(0xFF257DE0, colors.dataInsulin)
        assertColour(0xFF00B894, colors.dataMeal)
    }

    @Test
    fun darkDataColoursMatchDesignSystemSection22() {
        val colors = DdiaryDataColors.forDarkTheme(darkTheme = true)
        assertColour(0xFFE6E8EA, colors.dataGlucose)
        assertColour(0xFFE6E8EA, colors.dataFingerstick)
        assertColour(0xFF338CED, colors.dataInsulin)
        assertColour(0xFF00A888, colors.dataMeal)
    }

    @Test
    fun dataColoursExposeOnlyTheLevelATokens() {
        assertEquals(
            setOf("dataGlucose", "dataFingerstick", "dataInsulin", "dataMeal"),
            propertyNames(DdiaryDataColors::class.java),
        )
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
}
