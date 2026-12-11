package com.ddiary.mealai

import com.ddiary.llm.LlmImage

data class MealAnalysisInput(
    val text: String? = null,
    val photo: LlmImage? = null,
    val languageTag: String = "en",
) {
    init {
        require(!text.isNullOrBlank() || photo != null) {
            "MealAnalysisInput must include non-blank text or a photo"
        }
        require(text == null || text.length <= MAX_TEXT_LENGTH) {
            "MealAnalysisInput text length (${text?.length}) exceeds maximum of $MAX_TEXT_LENGTH characters"
        }
    }

    companion object {
        const val MAX_TEXT_LENGTH: Int = 2000
    }
}
