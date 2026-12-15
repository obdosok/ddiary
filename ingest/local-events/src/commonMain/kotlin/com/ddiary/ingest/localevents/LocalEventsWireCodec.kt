package com.ddiary.ingest.localevents

import com.ddiary.domain.DomainError
import com.ddiary.ingest.localevents.WireJson.fail
import com.ddiary.ingest.localevents.WireJson.optionalBoolean
import com.ddiary.ingest.localevents.WireJson.optionalDouble
import com.ddiary.ingest.localevents.WireJson.optionalString
import com.ddiary.ingest.localevents.WireJson.requireBoolean
import com.ddiary.ingest.localevents.WireJson.requireDouble
import com.ddiary.ingest.localevents.WireJson.requireLong
import com.ddiary.ingest.localevents.WireJson.requireNonNegativeLong
import com.ddiary.ingest.localevents.WireJson.requireString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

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
        val analysis: String?,
    ) : WirePayload
}

internal data class WirePage(
    val sourceId: String,
    val nextAfter: Long,
    val hasMore: Boolean,
    val events: List<WireEvent>,
)

internal object LocalEventsWireCodec {
    private const val SUPPORTED_VERSION = 1L
    private const val MAX_OCCURRED_AHEAD_MS = 60_000L
    private const val INSULIN_KIND_BOLUS = "bolus"
    private const val INSULIN_KIND_BASAL = "basal"
    private const val INSULIN_KIND_PRIME = "prime"
    private val json = Json

    fun decode(body: String): WirePage {
        val root = parseObject(body)
        if (root.requireLong("version") != SUPPORTED_VERSION) {
            throw WireFormatException("Unsupported events version")
        }
        val sourceId = root.requireString("source_id")
        if (sourceId.isBlank()) {
            throw WireFormatException("Missing source id")
        }
        return WirePage(
            sourceId = sourceId,
            nextAfter = root.requireNonNegativeLong("next_after"),
            hasMore = root.requireBoolean("has_more"),
            events = parseEvents(root),
        )
    }

    private fun parseObject(body: String): JsonObject {
        val root = try {
            json.parseToJsonElement(body)
        } catch (e: SerializationException) {
            throw WireFormatException("Malformed events JSON", e)
        }
        return root as? JsonObject ?: fail("Malformed events response")
    }

    private fun parseEvents(root: JsonObject): List<WireEvent> {
        val eventsElement = root["events"] as? JsonArray ?: fail("Missing events array")
        return eventsElement.mapNotNull { element ->
            val eventObject = element as? JsonObject ?: fail("Invalid event")
            decodeEvent(eventObject)
        }
    }

    private fun decodeEvent(obj: JsonObject): WireEvent? {
        val type = when (obj.requireString("type")) {
            "glucose" -> WireEntityType.GLUCOSE
            "insulin" -> WireEntityType.INSULIN
            "meal" -> WireEntityType.MEAL
            else -> return null
        }
        return decodeKnownEvent(type, obj)
    }

    private fun decodeKnownEvent(type: WireEntityType, obj: JsonObject): WireEvent? {
        val base = decodeCommonEvent(type, obj)
        return base.takeIf { it.deleted } ?: base.copy(
            payload = when (type) {
                WireEntityType.GLUCOSE -> decodeGlucosePayload(obj)
                WireEntityType.INSULIN -> decodeInsulinPayload(obj)
                WireEntityType.MEAL -> decodeMealPayload(obj)
            } ?: return null,
        )
    }

    private fun decodeCommonEvent(type: WireEntityType, obj: JsonObject): WireEvent {
        val id = obj.requireString("id")
        if (id.isBlank()) fail("Missing event id")
        val revision = obj.requireLong("revision")
        val occurredAtMs = parseEventTime(obj.requireString("occurred_at"))
        val receivedAtMs = parseEventTime(obj.requireString("received_at"))
        if (occurredAtMs - receivedAtMs > MAX_OCCURRED_AHEAD_MS) {
            throw DomainError.Validation(DomainError.Field.EVENT_TIME)
        }
        val deleted = obj.optionalBoolean("deleted") ?: false
        return WireEvent(type, id, revision, occurredAtMs, receivedAtMs, deleted, payload = null)
    }

    private fun parseEventTime(text: String): Long =
        Rfc3339Utc.parseEpochMillisOrNull(text)
            ?: throw DomainError.Validation(DomainError.Field.EVENT_TIME)

    private fun decodeGlucosePayload(obj: JsonObject): WirePayload.Glucose {
        val value = obj.requireDouble("value")
        val unit = obj.requireString("unit")
        if (unit != "mmol/L" && unit != "mg/dL") fail("Unsupported glucose unit")
        val source = obj.optionalString("source")
        return WirePayload.Glucose(value = value, unit = unit, source = source)
    }

    private fun decodeInsulinPayload(obj: JsonObject): WirePayload.Insulin? {
        val kind = obj.requireString("kind")
        if (kind != INSULIN_KIND_BOLUS && kind != INSULIN_KIND_BASAL && kind != INSULIN_KIND_PRIME) {
            return null
        }
        val units = obj.requireDouble("units")
        val product = obj.requireString("product")
        return WirePayload.Insulin(units = units, kind = kind, product = product)
    }

    private fun decodeMealPayload(obj: JsonObject): WirePayload.Meal {
        val text = obj.requireString("text")
        val carbsGrams = obj.optionalDouble("carbs_g")
        val carbsSource = obj.optionalString("carbs_source")
        val analysis = obj.optionalString("analysis")
        return WirePayload.Meal(text, carbsGrams, carbsSource, analysis)
    }
}
