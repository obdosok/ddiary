package com.ddiary.forecast.cli

/**
 * Reads a CSV text with a required header line; blank lines are ignored but counted in the line numbers. The header
 * may end with all of the [optional] columns; without them every line gets them as empty cells.
 */
object CsvTable {
    private const val BOM = '﻿'

    fun parse(
        fileName: String,
        text: String,
        header: List<String>,
        optional: List<String> = emptyList(),
    ): List<CsvLine> {
        val lines = text.removePrefix(BOM.toString()).lines()
        val first = lines.indexOfFirst { it.isNotBlank() }
        val found = if (first < 0) null else splitCells(lines[first])
        val accepted = if (optional.isEmpty()) listOf(header) else listOf(header, header + optional)
        if (found == null || found !in accepted) {
            val line = first.coerceAtLeast(0) + 1
            val optionalText = if (optional.isEmpty()) "" else "[,${optional.joinToString(",")}]"
            throw CsvFormatException("$fileName line $line: header must be ${header.joinToString(",")}$optionalText")
        }
        val width = found.size
        val padding = List(header.size + optional.size - width) { "" }
        return lines.withIndex().drop(first + 1).filter { it.value.isNotBlank() }.map { (index, line) ->
            val cells = splitCells(line)
            if (cells.size != width) {
                throw CsvFormatException("$fileName line ${index + 1}: expected $width columns")
            }
            CsvLine(fileName, index + 1, cells + padding)
        }
    }

    private fun splitCells(line: String): List<String> = line.split(',').map { it.trim() }
}
