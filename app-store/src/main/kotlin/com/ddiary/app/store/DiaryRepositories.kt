package com.ddiary.app.store

import com.ddiary.diary.ActivityRepository
import com.ddiary.diary.MealRepository
import com.ddiary.diary.SleepRepository

/** Meal, activity and sleep repositories shared by the sync and chart slices (ADR 0007). */
internal data class DiaryRepositories(
    val meals: MealRepository,
    val activity: ActivityRepository,
    val sleep: SleepRepository,
)
