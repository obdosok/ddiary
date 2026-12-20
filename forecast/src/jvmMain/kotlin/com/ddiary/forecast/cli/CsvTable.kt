package com.ddiary.forecast.cli

/** Reads a CSV text with a required header line; blank lines are ignored but counted in the line numbers. */
object CsvTable {
    private const val BOM = '﻿'

    fun parse(fileName: String, text: String, header: List<String>): List<CsvLine> {
        val lines = text.removePrefix(BOM.toString()).lines()
        val first = lines.indexOfFirst { it.isNotBlank() }
        if (first < 0 || splitCells(lines[first]) != header) {
            val line = first.coerceAtLeast(0) + 1
            throw CsvFormatException("$fileName line $line: header must be ${header.joinToString(",")}")
        }
        return lines.withIndex().drop(first + 1).filter { it.value.isNotBlank() }.map { (index, line) ->
            val cells = splitCells(line)
            if (cells.size != header.size) {
                throw CsvFormatException("$fileName line ${index + 1}: expected ${header.size} columns")
            }
            CsvLine(fileName, index + 1, cells)
        }
    }

    private fun splitCells(line: String): List<String> = line.split(',').map { it.trim() }
}
