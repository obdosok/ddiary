package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.AttributeList
import com.ddiary.platform.nfcpen.wire.ByteReader
import com.ddiary.platform.nfcpen.wire.ByteWriter

/** Model and serial from the GET response; null when the pen did not report them (spec 0005 5.1). */
internal class DeviceAttributes(val model: String?, val serial: String?)

internal object DeviceAttributesCodec {
    private const val ATTR_MODEL = 2344
    private const val ATTR_PRODUCTION_SPEC = 2349
    private const val SPEC_TYPE_SERIAL = 1
    private const val MAX_TEXT_BYTES = 64

    fun encodeGet(handle: Int): ByteArray = ByteWriter().u16(handle).u16(0).u16(0).toByteArray()

    fun decodeResponse(data: ByteArray): DeviceAttributes {
        val reader = ByteReader(data)
        reader.u16()
        val count = reader.u16()
        reader.requireLengthOfRest(reader.u16())
        val list = AttributeList.parse(reader.bytes(reader.remaining), count) as? AttributeList.Decoded ?: malformed()
        val model = list.attributes.firstOrNull { it.id == ATTR_MODEL }?.let { decodeModel(it.value) }
        val serial = list.attributes.firstOrNull { it.id == ATTR_PRODUCTION_SPEC }?.let { decodeSerial(it.value) }
        return DeviceAttributes(model, serial)
    }

    private fun decodeModel(value: ByteArray): String? {
        val reader = ByteReader(value)
        val parts = mutableListOf<String>()
        while (reader.remaining > 0) parts += text(reader.prefixed())
        return parts.filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { null }
    }

    private fun decodeSerial(value: ByteArray): String? {
        val reader = ByteReader(value)
        val count = reader.u16()
        reader.requireLengthOfRest(reader.u16())
        var serial: String? = null
        repeat(count) {
            val type = reader.u16()
            reader.u16()
            val entry = text(reader.prefixed())
            if (type == SPEC_TYPE_SERIAL && entry.isNotEmpty()) serial = entry
        }
        reader.requireEnd()
        return serial
    }

    private fun text(bytes: ByteArray): String {
        if (bytes.size > MAX_TEXT_BYTES) malformed()
        return String(bytes, Charsets.UTF_8).filter { it != '\u0000' }.trim()
    }
}
