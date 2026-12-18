package com.ddiary.diary

/**
 * The idle meal form's suggestions from one read (UI spec 0003 section 2a): the "Usually at this time" chips and the
 * "Recent · repeat" rows, which never repeat a meal a chip already shows.
 */
data class MealFormSuggestions(val chips: List<QuickMeal>, val recent: List<MealReading>)
