package com.ddiary.domain.meal

private const val MINUTES_ABOUT_15 = 15
private const val MINUTES_ABOUT_30 = 30
private const val MINUTES_OVER_45 = 45

/** How long a meal lasted; `null` means unknown (docs/specs/0001-core-domain.md). */
enum class MealDuration(val minutes: Int) {
    AT_ONCE(0),
    ABOUT_15(MINUTES_ABOUT_15),
    ABOUT_30(MINUTES_ABOUT_30),
    OVER_45(MINUTES_OVER_45),
    ;

    companion object {
        fun fromMinutes(minutes: Int): MealDuration? = entries.firstOrNull { it.minutes == minutes }
    }
}
