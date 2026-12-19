package com.ddiary.mealai

import com.ddiary.domain.meal.MealComponent
import com.ddiary.llm.LlmImage

/**
 * What one analysis may send to the model. There is deliberately no field for glucose, insulin or personal data
 * (docs/specs/0002-meal-ai.md). A refinement carries [previousDraft] (its components only) and [clarification].
 */
data class MealAnalysisInput(
    val text: String? = null,
    val photos: List<LlmImage> = emptyList(),
    val languageTag: String = "en",
    val mode: MealAnalysisMode = MealAnalysisMode.MEAL,
    val previousDraft: List<MealComponent>? = null,
    val clarification: String? = null,
) {
    init {
        require(!text.isNullOrBlank() || photos.isNotEmpty()) {
            "MealAnalysisInput must include non-blank text or a photo"
        }
        require(photos.size <= MAX_PHOTOS) {
            "MealAnalysisInput accepts at most $MAX_PHOTOS photos, got ${photos.size}"
        }
        require(text == null || text.length <= MAX_TEXT_LENGTH) {
            "MealAnalysisInput text length (${text?.length}) exceeds maximum of $MAX_TEXT_LENGTH characters"
        }
        require((previousDraft == null) == (clarification == null)) {
            "MealAnalysisInput previousDraft and clarification must be given together"
        }
        require(previousDraft == null || previousDraft.isNotEmpty()) {
            "MealAnalysisInput previousDraft must not be empty"
        }
        require(
            clarification == null || (clarification.isNotBlank() && clarification.length <= MAX_CLARIFICATION_LENGTH),
        ) {
            "MealAnalysisInput clarification must be non-blank and at most $MAX_CLARIFICATION_LENGTH characters"
        }
        require(mode != MealAnalysisMode.LABEL || (photos.size == 1 && previousDraft == null)) {
            "MealAnalysisInput label mode needs exactly one photo and no previous draft"
        }
    }

    val isRefinement: Boolean get() = previousDraft != null

    /** The raw bytes of [photos], for callers that cannot see `:llm` (the UI, ADR 0004). */
    val photoBytes: List<ByteArray> get() = photos.map { it.bytes }

    companion object {
        /**
         * An input carrying JPEG photos given as bytes, so a caller that cannot see `:llm` (the UI, ADR 0004) can
         * attach the meal photos (T04.33); the usual bounds apply.
         */
        fun withJpegPhotos(
            text: String?,
            jpegPhotos: List<ByteArray>,
            previousDraft: List<MealComponent>? = null,
            clarification: String? = null,
        ): MealAnalysisInput = MealAnalysisInput(
            text = text?.takeIf { it.isNotBlank() },
            photos = jpegPhotos.map { LlmImage(it, JPEG_MIME_TYPE) },
            previousDraft = previousDraft,
            clarification = clarification,
        )

        /** The label-mode input: one JPEG photo of a nutrition table and nothing else (T04.34, T05.12). */
        fun labelPhoto(jpeg: ByteArray): MealAnalysisInput = MealAnalysisInput(
            photos = listOf(LlmImage(jpeg, JPEG_MIME_TYPE)),
            mode = MealAnalysisMode.LABEL,
        )

        private const val JPEG_MIME_TYPE = "image/jpeg"

        /** Owner-set bound for photos in one request (T05.15, D187); more is refused before any call. */
        const val MAX_PHOTOS: Int = 3

        /** Owner-set bound for the meal text (T05.13, LLM10); longer text is refused before any call. */
        const val MAX_TEXT_LENGTH: Int = 500

        /** Owner-set bound for one refinement message (T05.13, LLM10). */
        const val MAX_CLARIFICATION_LENGTH: Int = 300
    }
}
