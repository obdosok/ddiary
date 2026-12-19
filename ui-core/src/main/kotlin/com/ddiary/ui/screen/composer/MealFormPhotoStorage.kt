package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.PhotoStoreResult
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.photo.PhotoCaptureResult
import com.ddiary.ui.photo.PhotoSource
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException

private val MEAL_PHOTO_FAILED = LogEventCode("ui.meal_photo_failed")
private val MEAL_PHOTO_UNREADABLE = LogEventCode("ui.meal_photo_unreadable")

internal suspend fun MealFormController.storePhoto(
    support: MealPhotoSupport,
    source: PhotoSource,
    traceId: TraceId,
): PhotoRef? {
    val jpeg = capturePhoto(support, source, traceId) ?: return null
    val saved = runCatching { support.store.save(jpeg, traceId) }
    rethrowFatal(saved.exceptionOrNull())
    saved.exceptionOrNull()?.let { logPhotoFailure(MEAL_PHOTO_FAILED, traceId, it) }
    // A returned failure was logged once by the store itself (ADR 0008).
    return (saved.getOrNull() as? PhotoStoreResult.Success)?.value
}

/** The re-encoded JPEG, or `null` with one redacted log record when the image could not be read. */
internal suspend fun MealFormController.capturePhoto(
    support: MealPhotoSupport,
    source: PhotoSource,
    traceId: TraceId,
): ByteArray? {
    val captured = runCatching { support.capture.capture(source) }
    rethrowFatal(captured.exceptionOrNull())
    val result = captured.getOrNull()
    val cause = captured.exceptionOrNull() ?: (result as? PhotoCaptureResult.Unreadable)?.cause
    cause?.let { logPhotoFailure(MEAL_PHOTO_UNREADABLE, traceId, it) }
    return (result as? PhotoCaptureResult.Ready)?.jpeg
}

internal suspend fun MealFormController.forget(ref: PhotoRef) {
    val support = environment.photos ?: return
    val traceId = TraceId(environment.idGenerator.nextId())
    val deleted = runCatching { support.store.delete(ref, traceId) }
    rethrowFatal(deleted.exceptionOrNull())
    deleted.exceptionOrNull()?.let { logPhotoFailure(MEAL_PHOTO_FAILED, traceId, it) }
}

internal suspend fun MealFormController.discardQuietly(source: PhotoSource) {
    val discarded = runCatching { environment.photos?.capture?.discard(source) }
    rethrowFatal(discarded.exceptionOrNull())
    discarded.exceptionOrNull()?.let {
        logPhotoFailure(MEAL_PHOTO_FAILED, TraceId(environment.idGenerator.nextId()), it)
    }
}

private fun rethrowFatal(failure: Throwable?) {
    if (failure is CancellationException || failure is Error) throw failure
}

private fun MealFormController.logPhotoFailure(code: LogEventCode, traceId: TraceId, failure: Throwable) {
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = code,
        traceId = traceId,
        failure = failure,
    )
}
