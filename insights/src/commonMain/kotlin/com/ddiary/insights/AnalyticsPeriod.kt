package com.ddiary.insights

private const val ONE_WEEK = 7
private const val TWO_WEEKS = 14
private const val ONE_MONTH = 30
private const val THREE_MONTHS = 90

/** Length of the analytics window in days (docs/specs/0007-insights.md §5). */
enum class AnalyticsPeriod(val days: Int) {
    DAYS_7(ONE_WEEK),
    DAYS_14(TWO_WEEKS),
    DAYS_30(ONE_MONTH),
    DAYS_90(THREE_MONTHS),
    ;

    companion object {
        val DEFAULT: AnalyticsPeriod = DAYS_14
    }
}
