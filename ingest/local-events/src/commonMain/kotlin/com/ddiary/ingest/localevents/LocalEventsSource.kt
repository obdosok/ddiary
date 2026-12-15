package com.ddiary.ingest.localevents

import com.ddiary.common.LocalOffsetResolver
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.PullBatch
import com.ddiary.domain.PullResult
import com.ddiary.domain.PullSource
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.MealSourceEvent
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.io.IOException

/**
 * One-page [PullSource] over the local companion events API v1
 * (docs/specs/local-events-api-v1.md, docs/specs/0005-ingestion-and-platform.md).
 */
class LocalEventsSource(
    httpClient: HttpClient,
    private val offsetResolver: LocalOffsetResolver,
    baseUrl: String = DEFAULT_BASE_URL,
    private val pageLimit: Int = DEFAULT_LIMIT,
) : PullSource<LocalEventsCursor> {
    private val client: HttpClient = httpClient
    private val eventsUrl: String = "${baseUrl.trim().trimEnd('/')}/api/v1/events"

    init {
        require(baseUrl.isNotBlank()) { "baseUrl must not be blank" }
        require(pageLimit in MIN_LIMIT..MAX_LIMIT) { "limit must be between $MIN_LIMIT and $MAX_LIMIT" }
    }

    override suspend fun fetchSince(cursor: LocalEventsCursor?): PullResult<LocalEventsCursor> {
        val after = cursor?.after ?: 0L
        val pinnedSourceId = cursor?.pinnedSourceId
        return try {
            val response = client.get(eventsUrl) {
                parameter("after", after)
                parameter("limit", pageLimit)
            }
            if (response.status == HttpStatusCode.Gone) {
                val probe = client.get(eventsUrl) {
                    parameter("after", 0L)
                    parameter("limit", pageLimit)
                }
                ensureSuccessStatus(probe.status)
                parsePage(probe.bodyAsText(), pinnedSourceId)
            } else {
                ensureSuccessStatus(response.status)
                parsePage(response.bodyAsText(), pinnedSourceId)
            }
        } catch (e: IOException) {
            throw DomainError.Network(e)
        }
    }

    private fun ensureSuccessStatus(status: HttpStatusCode) {
        if (status != HttpStatusCode.OK) {
            throw DomainError.Unavailable(UnexpectedStatusException(status.value))
        }
    }

    private fun parsePage(body: String, pinnedSourceId: String?): PullResult<LocalEventsCursor> = try {
        val page = LocalEventsWireCodec.decode(body)
        val effectivePinnedSourceId = pinnedSourceId ?: page.sourceId
        if (page.sourceId != effectivePinnedSourceId) {
            PullResult.NewSourceInstallation
        } else {
            val events = page.events.mapNotNull(::mapEvent)
            PullResult.Page(
                PullBatch(
                    events = events,
                    nextCursor = LocalEventsCursor(after = page.nextAfter, pinnedSourceId = effectivePinnedSourceId),
                    hasMore = page.hasMore,
                    skipped = page.skipped + (page.events.size - events.size),
                ),
            )
        }
    } catch (e: WireFormatException) {
        throw DomainError.Unavailable(e)
    }

    private fun mapEvent(event: WireEvent): SourceEvent? {
        val eventTime = resolveEventTime(event.occurredAtMs)
        if (event.deleted) return mapDeletedEvent(event, eventTime)
        return when (val payload = event.payload) {
            is WirePayload.Glucose -> mapGlucose(event, eventTime, payload)
            is WirePayload.Insulin -> mapInsulin(event, eventTime, payload)
            is WirePayload.Meal -> mapMeal(event, eventTime, payload)
            null -> null
        }
    }

    private fun resolveEventTime(utcEpochMs: Long): EventTime {
        val offsetSeconds = offsetResolver.offsetSecondsAt(utcEpochMs)
        return try {
            EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = offsetSeconds)
        } catch (e: IllegalArgumentException) {
            throw DomainError.Unavailable(e)
        }
    }

    private fun mapDeletedEvent(event: WireEvent, eventTime: EventTime): SourceEvent = when (event.type) {
        WireEntityType.GLUCOSE -> GlucoseSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = event.id,
            sourceRevision = event.revision,
            eventTime = eventTime,
        )
        WireEntityType.INSULIN -> InsulinSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = event.id,
            sourceRevision = event.revision,
            eventTime = eventTime,
        )
        WireEntityType.MEAL -> MealSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = event.id,
            sourceRevision = event.revision,
            eventTime = eventTime,
        )
    }

    private fun mapGlucose(event: WireEvent, eventTime: EventTime, payload: WirePayload.Glucose): SourceEvent? {
        val mgDl = when (payload.unit) {
            UNIT_MMOL_L -> payload.value * GlucoseValue.MG_DL_PER_MMOL_L
            UNIT_MG_DL -> payload.value
            else -> Double.NaN
        }
        if (!mgDl.isFinite()) return null
        return GlucoseSourceEvent.Active(
            source = SourceId.LOCAL_COMPANION,
            externalId = event.id,
            sourceRevision = event.revision,
            eventTime = eventTime,
            mgDl = mgDl,
            sourceChannel = payload.source,
        )
    }

    private fun mapInsulin(event: WireEvent, eventTime: EventTime, payload: WirePayload.Insulin): SourceEvent? {
        val kind = when (payload.kind) {
            KIND_BOLUS -> InsulinKind.BOLUS
            KIND_BASAL -> InsulinKind.BASAL
            KIND_PRIME -> InsulinKind.PRIME
            else -> null
        }
        val units = try {
            InsulinUnits(payload.units)
        } catch (ignored: IllegalArgumentException) {
            null
        }
        return if (kind == null || units == null) {
            null
        } else {
            InsulinSourceEvent.Active(
                source = SourceId.LOCAL_COMPANION,
                externalId = event.id,
                sourceRevision = event.revision,
                eventTime = eventTime,
                units = units,
                kind = kind,
                product = payload.product,
            )
        }
    }

    private fun mapMeal(event: WireEvent, eventTime: EventTime, payload: WirePayload.Meal): SourceEvent? {
        if (!isValidGrams(payload.carbsGrams) ||
            !isValidGrams(payload.proteinGrams) ||
            !isValidGrams(payload.fatGrams)
        ) {
            return null
        }
        val carbsSource = if (payload.carbsGrams != null) {
            payload.carbsSource?.let(CarbsSource::fromCode)
        } else {
            null
        }
        return MealSourceEvent.Active(
            source = SourceId.LOCAL_COMPANION,
            externalId = event.id,
            sourceRevision = event.revision,
            eventTime = eventTime,
            text = payload.text,
            reportedCarbsGrams = payload.carbsGrams,
            carbsSource = carbsSource,
            analysis = payload.analysis,
            reportedProteinGrams = payload.proteinGrams,
            reportedFatGrams = payload.fatGrams,
        )
    }

    private fun isValidGrams(value: Double?): Boolean =
        value == null || (value.isFinite() && value >= 0.0)

    private class UnexpectedStatusException(statusCode: Int) :
        Exception("Companion endpoint returned HTTP $statusCode")

    companion object {
        const val DEFAULT_BASE_URL: String = "http://127.0.0.1:29863"
        const val DEFAULT_LIMIT: Int = 500
        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 1_000
        private const val UNIT_MMOL_L = "mmol/L"
        private const val UNIT_MG_DL = "mg/dL"
        private const val KIND_BOLUS = "bolus"
        private const val KIND_BASAL = "basal"
        private const val KIND_PRIME = "prime"
    }
}
