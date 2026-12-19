package com.ddiary.cgmdirect

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Base64

/** Decodes the `json` extra of OOP2 replies; a reply that does not parse gives null. */
internal object Oop2ReplyParser {
    fun fram(json: String?): Oop2FramReply? = parse(json) { root ->
        Oop2FramReply(
            rowId = root.getInt(Oop2Wire.JSON_ROW_ID),
            decodedBuffer = root.optionalString(Oop2Wire.JSON_DECODED_BUFFER)?.let(::decode),
            trendBg = root.optJSONArray(Oop2Wire.JSON_TREND)?.doubles(),
            historicBg = root.optJSONArray(Oop2Wire.JSON_HISTORY)?.doubles(),
        )
    }

    fun credentials(json: String?): Oop2CredentialsReply? = parse(json) { root ->
        Oop2CredentialsReply(
            rowId = root.getInt(Oop2Wire.JSON_ROW_ID),
            nfcUnlockBuffer = root.optionalString(Oop2Wire.JSON_NFC_UNLOCK)?.let(::decode),
            btUnlockBuffer = root.optionalString(Oop2Wire.JSON_BT_UNLOCK)?.let(::decode),
            btUnlockBufferArray = root.optJSONArray(Oop2Wire.JSON_BT_UNLOCK_ARRAY)?.let { array ->
                List(array.length()) { decode(array.getString(it)) }
            },
            deviceName = root.optionalString(Oop2Wire.JSON_DEVICE_NAME) ?: Oop2Wire.DEFAULT_DEVICE_NAME,
        )
    }

    fun ble(json: String?): Oop2BleReply? = parse(json) { root ->
        Oop2BleReply(
            rowId = root.getInt(Oop2Wire.JSON_ROW_ID),
            timestampUtcMs = timestamp(root),
            currentMgDl = root.optJSONArray(Oop2Wire.JSON_TREND)?.takeIf { it.length() > 0 }?.getDouble(0),
        )
    }

    private fun timestamp(root: JSONObject): Long? =
        root.optionalString(Oop2Wire.JSON_TIMESTAMP)?.let { root.getLong(Oop2Wire.JSON_TIMESTAMP) }

    private fun <T> parse(json: String?, build: (JSONObject) -> T): T? = try {
        json?.let { build(JSONObject(it)) }
    } catch (expected: JSONException) {
        null
    } catch (expected: IllegalArgumentException) {
        null
    }

    private fun JSONObject.optionalString(name: String): String? =
        if (has(name) && !isNull(name)) getString(name) else null

    private fun JSONArray.doubles(): List<Double> = List(length()) { getDouble(it) }

    private fun decode(base64: String): ByteArray = Base64.getDecoder().decode(base64)
}
