package com.ddiary.ui.format

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.SignStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Locale

/** Locale-aware day header date for History, such as "12 December" (UI spec 0004 section 2). */
class HistoryDateFormatter(locale: Locale) {
    private val formatter = DateTimeFormatterBuilder()
        .appendValue(ChronoField.DAY_OF_MONTH, 1, 2, SignStyle.NOT_NEGATIVE)
        .appendLiteral(' ')
        .appendText(ChronoField.MONTH_OF_YEAR, TextStyle.FULL)
        .toFormatter(locale)

    fun formatDay(localEpochDay: Long): String = LocalDate.ofEpochDay(localEpochDay).format(formatter)
}
