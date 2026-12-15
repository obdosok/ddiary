package com.ddiary.ingest.localevents

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.time.Instant

internal class WireFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal enum class WireEntityType {
    GLUCOSE,
    INSULIN,
    MEAL,
}

internal data class WireEvent(
    val type: WireEntityType,
    val id: String,
    val revision: Long,
    val occurredAtMs: Long,
    val receivedAtMs: Long,
    val deleted: Boolean,
    val payload: WirePayload?,
)

internal sealed interface WirePayload {
    data class Glucose(val value: Double, val unit: String, val source: String?) : WirePayload

    data class Insulin(val units: Double, val kind: String, val product: String) : WirePayload

    data class Meal(
        val text: String,
        val carbsGrams: Double?,
        val carbsSource: String?,
        val proteinGrams: Double?,
        val fatGrams: Double?,
        val analysis: String?,
    ) : WirePayload
}

internal data class WirePage(
    val sourceId: String,
    val nextAfter: Long,
    val hasMore: Boolean,
    val events: List<WireEvent>,
    val skipped: Int,
)

@Serializable
private data class WireEnvelope(
    val version: Int,
    @SerialName("source_id") val sourceId: String,
    @SerialName("next_after") val nextAfter: Long,
    @SerialName("has_more") val hasMore: Boolean,
    val events: List<JsonElement>,
)

@Serializable
private data class WireCommon(
    val type: String,
    val id: String,
    val revision: Long,
    @SerialName("occurred_at") val occurredAt: String,
    @SerialName("received_at") val receivedAt: String,
    val deleted: Boolean = false,
)

@Serializable
private data class WireGlucose(
    val value: Double,
    val unit: String,
    val source: String? = null,
)

@Serializable
private data class WireInsulin(
    val units: Double,
    val kind: String,
    val product: String,
)

@Serializable
private data class WireMeal(
    val text: String,
    @SerialName("carbs_g") val carbsGrams: Double? = null,
    @SerialName("carbs_source") val carbsSource: String? = null,
    @SerialName("protein_g") val proteinGrams: Double? = null,
    @SerialName("fat_g") val fatGrams: Double? = null,
    val analysis: String? = null,
)

private data class EventTimes(val occurredAtMs: Long, val receivedAtMs: Long)

internal object LocalEventsWireCodec {
    private const val SUPPORTED_VERSION = 1
    private const val MIN_REVISION = 1L
    private const val MAX_OCCURRED_AHEAD_MS = 60_000L
    private const val TYPE_GLUCOSE = "glucose"
    private const val TYPE_INSULIN = "insulin"
    private const val TYPE_MEAL = "meal"
    private const val INSULIN_KIND_BOLUS = "bolus"
    private const val INSULIN_KIND_BASAL = "basal"
    private const val INSULIN_KIND_PRIME = "prime"
    private val insulinKinds = setOf(INSULIN_KIND_BOLUS, INSULIN_KIND_BASAL, INSULIN_KIND_PRIME)
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(body: String): WirePage {
        val envelope = decodeEnvelope(body)
        if (envelope.version != SUPPORTED_VERSION) fail("Unsupported events version")
        if (envelope.sourceId.isBlank()) fail("Missing source id")
        if (envelope.nextAfter < 0L) fail("Invalid next cursor")
        val events = envelope.events.map(::decodeEvent).filterNotNull()
        return WirePage(
            sourceId = envelope.sourceId,
            nextAfter = envelope.nextAfter,
            hasMore = envelope.hasMore,
            events = events,
            skipped = envelope.events.size - events.size,
        )
    }

    private fun decodeEnvelope(body: String): WireEnvelope {
        val root = parseJson(body)
        val obj = root as? JsonObject ?: fail("Malformed events response")
        return try {
            json.decodeFromJsonElement<WireEnvelope>(obj)
        } catch (e: SerializationException) {
            fail("Malformed events envelope", e)
        }
    }

    private fun parseJson(body: String): JsonElement = try {
        json.parseToJsonElement(body)
    } catch (e: SerializationException) {
        fail("Malformed events JSON", e)
    }

    private fun decodeEvent(element: JsonElement): WireEvent? {
        val obj = element as? JsonObject ?: return null
        val common = decodeOrNull<WireCommon>(obj)
        val type = common?.type?.let { raw ->
            when (raw) {
                TYPE_GLUCOSE -> WireEntityType.GLUCOSE
                TYPE_INSULIN -> WireEntityType.INSULIN
                TYPE_MEAL -> WireEntityType.MEAL
                else -> null
            }
        }
        val times = common?.let(::eventTimes)
        return if (common == null || type == null || times == null) {
            null
        } else {
            buildEvent(type, common, times, obj)
        }
    }

    private fun eventTimes(common: WireCommon): EventTimes? {
        val headerValid = common.id.isNotBlank() && common.revision >= MIN_REVISION
        val occurredAtMs = parseInstantOrNull(common.occurredAt)
        val receivedAtMs = parseInstantOrNull(common.receivedAt)
        val times = if (occurredAtMs != null && receivedAtMs != null &&
            occurredAtMs - receivedAtMs <= MAX_OCCURRED_AHEAD_MS
        ) {
            EventTimes(occurredAtMs, receivedAtMs)
        } else {
            null
        }
        return if (headerValid) times else null
    }

    private fun buildEvent(
        type: WireEntityType,
        common: WireCommon,
        times: EventTimes,
        obj: JsonObject,
    ): WireEvent? = if (common.deleted) {
        WireEvent(type, common.id, common.revision, times.occurredAtMs, times.receivedAtMs, true, null)
    } else {
        decodePayload(type, obj)?.let {
            WireEvent(type, common.id, common.revision, times.occurredAtMs, times.receivedAtMs, false, it)
        }
    }

    private fun decodePayload(type: WireEntityType, obj: JsonObject): WirePayload? = when (type) {
        WireEntityType.GLUCOSE -> decodeOrNull<WireGlucose>(obj)?.let { wire ->
            WirePayload.Glucose(wire.value, wire.unit, wire.source)
        }
        WireEntityType.INSULIN -> decodeOrNull<WireInsulin>(obj)
            ?.takeIf { it.kind in insulinKinds }
            ?.let { WirePayload.Insulin(it.units, it.kind, it.product) }
        WireEntityType.MEAL -> decodeOrNull<WireMeal>(obj)?.let { wire ->
            WirePayload.Meal(
                text = wire.text,
                carbsGrams = wire.carbsGrams,
                carbsSource = wire.carbsSource,
                proteinGrams = wire.proteinGrams,
                fatGrams = wire.fatGrams,
                analysis = wire.analysis,
            )
        }
    }

    private inline fun <reified T> decodeOrNull(obj: JsonObject): T? = try {
        json.decodeFromJsonElement<T>(obj)
    } catch (ignored: SerializationException) {
        null
    }

    private fun parseInstantOrNull(text: String): Long? = try {
        Instant.parse(text).toEpochMilliseconds()
    } catch (ignored: IllegalArgumentException) {
        null
    }

    private fun fail(message: String, cause: Throwable? = null): Nothing =
        throw WireFormatException(message, cause)
}
