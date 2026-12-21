package com.ddiary.forecast.cli

import com.ddiary.forecast.ForecastReading
import com.ddiary.model.BolusDose

/**
 * The three exported CSV files: `timeMs,mgDl`; `timeMs,carbsGrams,fatGrams,proteinGrams` with an optional trailing
 * `components` column ([ComponentCell], docs/specs/0012-forecast.md); `timeMs,units,insulinId`.
 */
object DiaryCsv {
    private val READINGS_HEADER = listOf("timeMs", "mgDl")
    private val MEALS_HEADER = listOf("timeMs", "carbsGrams", "fatGrams", "proteinGrams")
    private val MEALS_OPTIONAL = listOf("components")
    private val INSULIN_HEADER = listOf("timeMs", "units", "insulinId")

    private const val COLUMN_VALUE = 1
    private const val COLUMN_FAT = 2
    private const val COLUMN_PROTEIN = 3
    private const val COLUMN_COMPONENTS = 4

    /** Readings oldest first. */
    fun readings(fileName: String, text: String): List<ForecastReading> =
        CsvTable.parse(fileName, text, READINGS_HEADER).map { line ->
            val mgDl = line.double(COLUMN_VALUE)
            if (mgDl <= 0.0) line.fail("column 2 must be positive")
            ForecastReading(line.long(0), mgDl)
        }.sortedBy { it.timeMs }

    fun meals(fileName: String, text: String): List<MealRow> =
        CsvTable.parse(fileName, text, MEALS_HEADER, MEALS_OPTIONAL).map { line ->
            val carbs = line.double(COLUMN_VALUE)
            val fat = line.optionalDouble(COLUMN_FAT)
            val protein = line.optionalDouble(COLUMN_PROTEIN)
            if (carbs < 0.0 || (fat ?: 0.0) < 0.0 || (protein ?: 0.0) < 0.0) line.fail("a macro is negative")
            MealRow(line.long(0), carbs, fat, protein, ComponentCell.parse(line, line.cells[COLUMN_COMPONENTS]))
        }.sortedBy { it.timeMs }

    fun insulin(fileName: String, text: String): List<BolusDose> =
        CsvTable.parse(fileName, text, INSULIN_HEADER).map { line ->
            val units = line.double(COLUMN_VALUE)
            if (units < 0.0) line.fail("column 2 must not be negative")
            BolusDose(line.long(0), units, line.text(COLUMN_FAT))
        }.sortedBy { it.timeMs }
}
