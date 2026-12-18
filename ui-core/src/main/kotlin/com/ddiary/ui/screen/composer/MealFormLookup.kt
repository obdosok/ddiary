package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException

private val SUGGEST_FAILED = LogEventCode("ui.meal_suggest_failed")

// A failed lookup only hides the suggestions; the query text is user input and is never logged.
internal suspend fun <T> MealFormController.guardedLookup(lookup: suspend () -> T): T? {
    val outcome = runCatching { lookup() }
    val failure = outcome.exceptionOrNull() ?: return outcome.getOrNull()
    if (failure is CancellationException || failure is Error) throw failure
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = SUGGEST_FAILED,
        traceId = TraceId(environment.idGenerator.nextId()),
        failure = failure,
    )
    return null
}
