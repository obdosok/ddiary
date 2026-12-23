package com.ddiary.model

import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.diary.GlucoseSampleReadRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository

/** The reads of [DailyBalanceIsfService]. */
class DailyBalanceSources(
    val insulin: InsulinRangeReadRepository,
    val meals: MealRepository,
    val samples: GlucoseSampleReadRepository,
    val profile: ModelProfileRepository,
)
