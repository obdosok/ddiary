package com.ddiary.model

import com.ddiary.domain.meal.MealRecord

/** A stored meal and the time it was eaten, epoch milliseconds. */
class TimedMeal(val timeMs: Long, val meal: MealRecord)
