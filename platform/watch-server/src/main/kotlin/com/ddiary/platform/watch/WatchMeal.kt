package com.ddiary.platform.watch

/** The last meal of the feed: [food] is its carbohydrates ("45 g"), never its name. */
data class WatchMeal(val food: String, val timeMs: Long)
