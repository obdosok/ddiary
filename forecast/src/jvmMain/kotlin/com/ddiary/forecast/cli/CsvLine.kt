package com.ddiary.forecast.cli

/** A data line of a CSV file: its physical [lineNumber] and the trimmed [cells]. */
class CsvLine(private val fileName: String, val lineNumber: Int, val cells: List<String>) {
    fun fail(what: String): Nothing = throw CsvFormatException("$fileName line $lineNumber: $what")

    fun long(index: Int): Long = cells[index].toLongOrNull() ?: fail("column ${index + 1} is not an integer")

    fun double(index: Int): Double =
        cells[index].toDoubleOrNull()?.takeIf { it.isFinite() } ?: fail("column ${index + 1} is not a number")

    fun optionalDouble(index: Int): Double? = if (cells[index].isEmpty()) null else double(index)

    fun text(index: Int): String = cells[index].ifEmpty { fail("column ${index + 1} is empty") }
}
