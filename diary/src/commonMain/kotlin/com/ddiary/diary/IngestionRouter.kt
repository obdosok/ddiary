package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.activity.ActivitySourceEvent
import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.meal.MealSourceEvent

/**
 * Splits a page of source-neutral events by entity and sends each non-empty batch through that
 * entity's sole entry service, preserving event order; unknown event types are counted as skipped
 * (docs/specs/0004-diary.md).
 */
class IngestionRouter(
    private val glucose: GlucoseEntryService,
    private val insulin: InsulinEntryService,
    private val meal: MealEntryService,
    private val activity: ActivityEntryService? = null,
) {
    suspend fun route(events: List<SourceEvent>, traceId: TraceId): RouteResult {
        val glucoseEvents = mutableListOf<GlucoseSourceEvent>()
        val insulinEvents = mutableListOf<InsulinSourceEvent>()
        val mealEvents = mutableListOf<MealSourceEvent>()
        val activityEvents = mutableListOf<ActivitySourceEvent>()
        var skipped = 0
        for (event in events) {
            when (event) {
                is GlucoseSourceEvent -> glucoseEvents += event
                is InsulinSourceEvent -> insulinEvents += event
                is MealSourceEvent -> mealEvents += event
                is ActivitySourceEvent -> if (activity == null) skipped++ else activityEvents += event
                else -> skipped++
            }
        }
        var written = 0
        var ignored = 0
        var unmatchedProduct = 0
        if (glucoseEvents.isNotEmpty()) {
            val result = glucose.importBatch(glucoseEvents, traceId)
            written += result.written
            ignored += result.ignored
            skipped += result.skippedInvalid + result.skippedFuture
        }
        if (insulinEvents.isNotEmpty()) {
            val result = insulin.importBatch(insulinEvents, traceId)
            written += result.written
            ignored += result.ignored
            skipped += result.skipped
            unmatchedProduct += result.unmatchedProduct
        }
        if (mealEvents.isNotEmpty()) {
            val result = meal.importBatch(mealEvents, traceId)
            written += result.written
            ignored += result.ignored
            skipped += result.skippedInvalid + result.skippedFuture
        }
        if (activity != null && activityEvents.isNotEmpty()) {
            val result = activity.importBatch(activityEvents, traceId)
            written += result.written
            ignored += result.ignored
            skipped += result.skippedInvalid + result.skippedFuture
        }
        return RouteResult(
            written = written,
            ignored = ignored,
            skipped = skipped,
            unmatchedProduct = unmatchedProduct,
        )
    }
}
