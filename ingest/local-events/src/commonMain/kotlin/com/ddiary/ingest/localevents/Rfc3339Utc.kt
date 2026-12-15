package com.ddiary.ingest.localevents

internal object Rfc3339Utc {
    private const val MILLIS_PER_SECOND = 1_000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L
    private const val SECONDS_PER_DAY = 86_400L
    private const val DAYS_PER_ERA = 146_097L
    private const val ICE_OFFSET_DAYS = 719_468L
    private const val DAYS_PER_YEAR = 365L
    private const val LEAP_YEAR_PERIOD = 4
    private const val CENTURY_PERIOD = 100L
    private const val YEARS_PER_ERA = 400L
    private const val NEGATIVE_ERA_BIAS = 399L
    private const val MONTH_SHIFT = 3
    private const val MONTH_FALLBACK_SHIFT = 9
    private const val MONTH_DAY_NUMERATOR = 153
    private const val MONTH_DAY_ROUNDING = 2
    private const val MONTH_DAY_DENOMINATOR = 5
    private const val DAYS_31 = 31
    private const val DAYS_30 = 30
    private const val DAYS_28 = 28
    private const val DAYS_29 = 29
    private const val MONTH_JANUARY = 1
    private const val MONTH_FEBRUARY = 2
    private const val MONTH_MARCH = 3
    private const val MONTH_APRIL = 4
    private const val MONTH_MAY = 5
    private const val MONTH_JUNE = 6
    private const val MONTH_JULY = 7
    private const val MONTH_AUGUST = 8
    private const val MONTH_SEPTEMBER = 9
    private const val MONTH_OCTOBER = 10
    private const val MONTH_NOVEMBER = 11
    private const val MONTH_DECEMBER = 12
    private const val MONTH_MIN = 1
    private const val MONTH_MAX = 12
    private const val HOUR_MAX = 23
    private const val MINUTE_MAX = 59
    private const val SECOND_MAX = 59
    private const val GROUP_YEAR = 1
    private const val GROUP_MONTH = 2
    private const val GROUP_DAY = 3
    private const val GROUP_HOUR = 4
    private const val GROUP_MINUTE = 5
    private const val GROUP_SECOND = 6
    private const val GROUP_MILLIS = 7
    private val timestampPattern = Regex(
        "(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})\\.(\\d{3})Z",
    )

    /** Parses the contract's UTC RFC 3339 form `YYYY-MM-DDTHH:MM:SS.sssZ`; returns null when invalid. */
    fun parseEpochMillisOrNull(text: String): Long? {
        val match = timestampPattern.matchEntire(text) ?: return null
        return parseGroups(match.groupValues)
    }

    private fun parseGroups(groups: List<String>): Long? {
        val year = groups[GROUP_YEAR].toInt()
        val month = groups[GROUP_MONTH].toInt()
        val day = groups[GROUP_DAY].toInt()
        val hour = groups[GROUP_HOUR].toInt()
        val minute = groups[GROUP_MINUTE].toInt()
        val second = groups[GROUP_SECOND].toInt()
        val millis = groups[GROUP_MILLIS].toInt()
        return if (isValidDate(year, month, day) && isValidTime(hour, minute, second)) {
            val days = daysFromCivil(year, month, day)
            val seconds = days * SECONDS_PER_DAY +
                hour * SECONDS_PER_HOUR +
                minute * SECONDS_PER_MINUTE +
                second
            seconds * MILLIS_PER_SECOND + millis
        } else {
            null
        }
    }

    private fun isValidDate(year: Int, month: Int, day: Int): Boolean =
        month in MONTH_MIN..MONTH_MAX && day in 1..daysInMonth(year, month)

    private fun isValidTime(hour: Int, minute: Int, second: Int): Boolean =
        hour in 0..HOUR_MAX && minute in 0..MINUTE_MAX && second in 0..SECOND_MAX

    private fun daysInMonth(year: Int, month: Int): Int = when (month) {
        MONTH_JANUARY, MONTH_MARCH, MONTH_MAY, MONTH_JULY, MONTH_AUGUST, MONTH_OCTOBER, MONTH_DECEMBER -> DAYS_31
        MONTH_APRIL, MONTH_JUNE, MONTH_SEPTEMBER, MONTH_NOVEMBER -> DAYS_30
        else -> if (isLeapYear(year)) DAYS_29 else DAYS_28
    }

    private fun isLeapYear(year: Int): Boolean {
        val yearLong = year.toLong()
        return yearLong % LEAP_YEAR_PERIOD == 0L &&
            (yearLong % CENTURY_PERIOD != 0L || yearLong % YEARS_PER_ERA == 0L)
    }

    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val adjustedYear = if (month <= MONTH_FEBRUARY) year - 1L else year.toLong()
        val era = (if (adjustedYear >= 0) adjustedYear else adjustedYear - NEGATIVE_ERA_BIAS) / YEARS_PER_ERA
        val yearOfEra = adjustedYear - era * YEARS_PER_ERA
        val shiftedMonth = month + (if (month > MONTH_FEBRUARY) -MONTH_SHIFT else MONTH_FALLBACK_SHIFT)
        val dayOfYear = (MONTH_DAY_NUMERATOR * shiftedMonth + MONTH_DAY_ROUNDING) /
            MONTH_DAY_DENOMINATOR + day - 1
        val dayOfEra = yearOfEra * DAYS_PER_YEAR + yearOfEra / LEAP_YEAR_PERIOD -
            yearOfEra / CENTURY_PERIOD + dayOfYear
        return era * DAYS_PER_ERA + dayOfEra - ICE_OFFSET_DAYS
    }
}
