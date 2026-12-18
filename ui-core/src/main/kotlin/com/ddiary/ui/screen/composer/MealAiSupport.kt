package com.ddiary.ui.screen.composer

import com.ddiary.diary.AiAccess

/** AI collaborators of the meal form; absent while a build has no AI wiring. */
class MealAiSupport(
    val access: AiAccess,
    val analysis: MealAiAnalysis,
)
