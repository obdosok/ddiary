package com.ddiary.ui.screen.composer

import com.ddiary.common.TraceId
import com.ddiary.diary.PhotoStoreResult
import com.ddiary.mealai.MealAnalysisInput

/** The request body of a turn, or `null` when a meal photo cannot be read back (the store logs why). */
internal suspend fun analysisInput(environment: MealFormEnvironment, turn: MealAiTurn): MealAnalysisInput? {
    val label = turn.label
    val jpegs = if (label == null) readPhotos(environment, turn) else null
    return when {
        label != null -> MealAnalysisInput.labelPhoto(label.jpeg)
        jpegs != null -> MealAnalysisInput.withJpegPhotos(
            text = turn.text,
            jpegPhotos = jpegs,
            previousDraft = turn.previousDrafts?.map { requireNotNull(it.toMealComponentOrNull()) },
            clarification = turn.clarification,
        )
        else -> null
    }
}

/** The stored JPEGs of the turn's photos in order, or `null` when one cannot be read (the store logs why). */
private suspend fun readPhotos(environment: MealFormEnvironment, turn: MealAiTurn): List<ByteArray>? {
    val store = environment.photos?.store
    val jpegs = turn.photos.map { ref ->
        store?.let { (it.read(ref, TraceId(environment.idGenerator.nextId())) as? PhotoStoreResult.Success)?.value }
    }
    return if (jpegs.all { it != null }) jpegs.filterNotNull() else null
}
