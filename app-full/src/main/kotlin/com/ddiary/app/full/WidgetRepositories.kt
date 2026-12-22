package com.ddiary.app.full

import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.diary.SettingsRepository

/** The diary reads the widget and the background jobs run on. */
internal class WidgetRepositories(
    val glucose: GlucoseRepository,
    val meals: MealRepository,
    val insulin: InsulinRangeReadRepository,
    val settings: SettingsRepository,
)
