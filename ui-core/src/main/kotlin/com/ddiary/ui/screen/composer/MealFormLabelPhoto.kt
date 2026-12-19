package com.ddiary.ui.screen.composer

import com.ddiary.common.TraceId
import com.ddiary.mealai.MealAnalysisResult
import com.ddiary.ui.photo.PhotoSource
import kotlinx.coroutines.launch

/** The photo row is offered only where the camera and the AI call are wired (T04.34). */
internal val MealFormController.labelPhotoWired: Boolean get() = environment.photos != null && environment.ai != null

/**
 * The camera returned a picture of a nutrition table: it is re-encoded and sent alone in label mode, through the same
 * AI gate as Parse. It is not stored with the meal; the result is one `label` component (UI spec 0003 section 9).
 */
fun MealFormController.onLabelPhotoPicked(source: PhotoSource) {
    val support = environment.photos
    if (support == null || environment.ai == null || !store.current().meal.canChangePhotos()) {
        environment.scope.launch { discardQuietly(source) }
        return
    }
    val startSession = session
    val startEpoch = closeEpoch
    store.updateMeal { it.copy(photoBusy = true, barcode = MealBarcodeState(), ai = it.ai.copy(error = null)) }
    environment.scope.launch {
        var jpeg: ByteArray? = null
        try {
            jpeg = capturePhoto(support, source, TraceId(environment.idGenerator.nextId()))
        } finally {
            if (startSession == session && startEpoch == closeEpoch) store.updateMeal { it.copy(photoBusy = false) }
        }
        if (startSession == session && startEpoch == closeEpoch) {
            if (jpeg == null) {
                store.updateMeal { it.copy(ai = it.ai.copy(error = MealAiFormError.PHOTO)) }
            } else {
                startAi(MealAiTurn(text = "", label = LabelPhoto(jpeg)), agreedHost = null)
            }
        }
    }
}

internal fun MealFormUiState.withLabel(
    result: MealAnalysisResult.Success,
    done: MealAiResponse.Done,
    newKeys: List<Long>,
    formatter: MealNumberFormatter,
): MealFormUiState = copy(
    components = components + result.draft.components.mapIndexed { index, component ->
        component.toDraft(newKeys[index], formatter).withStartingBasis(formatter)
    },
    noComponentsError = false,
    saveErrorVisible = false,
    ai = ai.copy(inFlight = false, refining = false, providerName = done.providerName),
)
