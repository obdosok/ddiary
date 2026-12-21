package com.ddiary.forecast.cli

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit

/**
 * The optional `components` cell of the meals file (docs/specs/0012-forecast.md, backtest CLI): components separated
 * by `;`, each `texture|sugarsShare|carbsGrams|fatGrams|proteinGrams`. An empty texture or sugars share is unknown,
 * an empty fat or protein counts as 0, and an empty cell is a meal with totals only. Errors name no value.
 */
internal object ComponentCell {
    private const val FIELDS = 5
    private const val TEXTURE = 0
    private const val SUGARS_SHARE = 1
    private const val CARBS = 2
    private const val FAT = 3
    private const val PROTEIN = 4

    fun parse(line: CsvLine, cell: String): List<MealComponent> =
        if (cell.isEmpty()) {
            emptyList()
        } else {
            cell.split(';').mapIndexed { index, text -> component(line, index + 1, text) }
        }

    private fun component(line: CsvLine, number: Int, text: String): MealComponent {
        val prefix = "component $number"
        val fields = text.split('|').map { it.trim() }
        if (fields.size != FIELDS) line.fail("$prefix must have $FIELDS fields")
        val texture = textureOf(line, prefix, fields[TEXTURE])
        val sugarsShare = numberOf(line, prefix, fields, SUGARS_SHARE)
        if (sugarsShare != null && sugarsShare !in 0.0..1.0) line.fail("$prefix sugars share must be within 0..1")
        val carbs = numberOf(line, prefix, fields, CARBS) ?: line.fail("$prefix needs carbs")
        val fat = numberOf(line, prefix, fields, FAT) ?: 0.0
        val protein = numberOf(line, prefix, fields, PROTEIN) ?: 0.0
        if (minOf(carbs, fat, protein) < 0.0) line.fail("$prefix has a negative macro")
        return MealComponent(
            name = "component $number",
            naturalUnit = NaturalUnit.PORTION,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbs, protein, fat),
            texture = texture,
            sugarsShare = sugarsShare,
        )
    }

    private fun textureOf(line: CsvLine, prefix: String, code: String): MealTexture? =
        if (code.isEmpty()) null else MealTexture.fromCode(code) ?: line.fail("$prefix has an unknown texture")

    private fun numberOf(line: CsvLine, prefix: String, fields: List<String>, index: Int): Double? {
        val field = fields[index]
        if (field.isEmpty()) return null
        val value = field.toDoubleOrNull()?.takeIf { it.isFinite() }
        return value ?: line.fail("$prefix field ${index + 1} is not a number")
    }
}
