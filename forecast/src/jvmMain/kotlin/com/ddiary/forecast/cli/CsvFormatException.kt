package com.ddiary.forecast.cli

/** A malformed input file; the message holds the file name and the line number, never a value of the line. */
class CsvFormatException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)
