package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.wire.Apdu
import com.ddiary.platform.nfcpen.wire.ByteWriter

/** Hand-built pen messages for scripted fake pens; each helper writes the spec 0005 5.1 layout directly. */
internal object PenMessages {
    const val SERIAL = "SN123456"
    const val MODEL_NAME = "NovoPen 6"
    const val MANUFACTURER = "Novo Nordisk"
    const val FLAGS_OK = 0x08000000L
    private const val PROTOCOL_20601 = 0x4E79
    private const val SEGMENT_MAP = 2638
    private const val USAGE_COUNT = 2427
    private val LAYOUT = listOf(13313 to 2646, 13314 to 2662, 61440 to 2662)

    fun attribute(id: Int, value: ByteArray): ByteArray = ByteWriter().u16(id).lengthPrefixed(value).toByteArray()

    fun information(systemIdSize: Int = 8): ByteArray = ByteWriter()
        .u32(0x00008000).u16(0x8000).u32(0x00008000).u32(0x80000000).u32(0x00800000)
        .lengthPrefixed(ByteArray(systemIdSize) { (it + 1).toByte() })
        .u16(0x4000).u32(0x00000001).u16(0).u16(0)
        .toByteArray()

    fun association(
        elements: List<Pair<Int, ByteArray>> = listOf(PROTOCOL_20601 to information()),
    ): ByteArray {
        val body = ByteWriter()
        elements.forEach { (protocol, data) -> body.u16(protocol).lengthPrefixed(data) }
        val rest = body.toByteArray()
        val request = ByteWriter().u32(0x80000000).u16(elements.size).u16(rest.size).bytes(rest).toByteArray()
        return Apdu.encode(Apdu.Choice.AARQ, request)
    }

    fun eventReport(invokeId: Int, time: Long, type: Int, body: ByteArray): ByteArray {
        val data = ByteWriter().u16(0).u32(time).u16(type).u16(body.size).bytes(body).toByteArray()
        return PenMessage.encodeData(invokeId, 0x0101, data)
    }

    fun configuration(
        invokeId: Int = 7,
        unitCode: Int? = 5472,
        extra: List<ByteArray> = listOf(attribute(9999, hex4())),
    ): ByteArray {
        val attributes = listOfNotNull(unitCode?.let { attribute(2454, ByteWriter().u16(it).toByteArray()) }) +
            attribute(2385, ByteWriter().u16(2).toByteArray()) + extra
        val objectBytes = ByteWriter().u16(1).u16(1).u16(attributes.size)
            .lengthPrefixed(attributes.fold(ByteArray(0)) { acc, next -> acc + next }).toByteArray()
        val body = ByteWriter().u16(0x0102).u16(1).lengthPrefixed(objectBytes).toByteArray()
        return eventReport(invokeId, 0, 3356, body)
    }

    private fun hex4(): ByteArray = byteArrayOf(1, 2, 3, 4)

    fun getResponse(
        model: Boolean = true,
        serial: String? = SERIAL,
        extra: List<ByteArray> = listOf(attribute(2447, ByteWriter().u32(5_000_000).toByteArray())),
    ): ByteArray {
        val modelValue = ByteWriter()
            .lengthPrefixed(MANUFACTURER.toByteArray())
            .lengthPrefixed(MODEL_NAME.toByteArray())
        val serialEntries = ByteWriter().u16(2).u16(0).lengthPrefixed("other".toByteArray())
            .u16(1).u16(0).lengthPrefixed(serial.orEmpty().toByteArray()).toByteArray()
        val serialValue = ByteWriter().u16(2).u16(serialEntries.size).bytes(serialEntries).toByteArray()
        val attributes = listOfNotNull(
            if (model) attribute(2344, modelValue.toByteArray()) else null,
            serial?.let { attribute(2349, serialValue) },
        ) + extra
        val data = ByteWriter().u16(0).u16(attributes.size)
        val joined = attributes.fold(ByteArray(0)) { acc, next -> acc + next }
        return PenMessage.encodeData(3, 0x0203, data.u16(joined.size).bytes(joined).toByteArray())
    }

    fun segmentMap(layout: List<Pair<Int, Int>> = LAYOUT, metric: Int = 130, valueMapLength: Int = 4): ByteArray {
        val entries = ByteWriter()
        layout.forEach { (objectType, attributeId) ->
            entries.u16(0).u16(metric).u16(objectType).u16(1).u16(1).u16(valueMapLength)
            if (valueMapLength == 4) entries.u16(attributeId).u16(4) else entries.bytes(ByteArray(valueMapLength))
        }
        val bytes = entries.toByteArray()
        return ByteWriter().u16(0).u16(layout.size).u16(bytes.size).bytes(bytes).toByteArray()
    }

    fun segmentInfoResponse(segments: List<Pair<Int, Long>>, map: ByteArray = segmentMap()): ByteArray {
        val entries = ByteWriter()
        segments.forEach { (instance, usage) ->
            val attributes = attribute(SEGMENT_MAP, map) + attribute(USAGE_COUNT, ByteWriter().u32(usage).toByteArray())
            entries.u16(instance).u16(2).lengthPrefixed(attributes)
        }
        val list = entries.toByteArray()
        val payload = ByteWriter().u16(segments.size).u16(list.size).bytes(list).toByteArray()
        return actionResponse(0x0C0D, payload)
    }

    fun actionResponse(type: Int, payload: ByteArray, invokeId: Int = 4): ByteArray =
        PenMessage.encodeData(
            invokeId,
            0x0207,
            ByteWriter().u16(0x0100).u16(type).lengthPrefixed(payload).toByteArray(),
        )

    fun transferResponse(instance: Int, code: Int = 0): ByteArray =
        actionResponse(0x0C1C, ByteWriter().u16(instance).u16(code).toByteArray())

    fun dataReport(
        invokeId: Int,
        reportTime: Long,
        instance: Int,
        firstIndex: Long,
        entries: List<ByteArray>,
    ): ByteArray =
        build(invokeId, reportTime, instance to firstIndex, entries, entries.size)

    /** A report whose declared entry count differs from the bytes it carries. */
    fun lyingDataReport(instance: Int, entries: List<ByteArray>, declaredCount: Int): ByteArray =
        build(1, 100, instance to 0L, entries, declaredCount)

    private fun build(
        invokeId: Int,
        reportTime: Long,
        position: Pair<Int, Long>,
        entries: List<ByteArray>,
        declaredCount: Int,
    ): ByteArray {
        val packed = entries.fold(ByteArray(0)) { acc, next -> acc + next }
        val body = ByteWriter().u16(position.first).u32(position.second).u32(declaredCount.toLong()).u16(0)
            .u16(packed.size).bytes(packed).toByteArray()
        return eventReport(invokeId, reportTime, 3361, body)
    }

    fun entry(relative: Long, tenths: Int, flags: Long = FLAGS_OK, upper: Int = 0xFF00): ByteArray =
        ByteWriter().u32(relative).u32((upper.toLong() shl 16) or tenths.toLong()).u32(flags).toByteArray()

    fun release(): ByteArray = Apdu.encode(Apdu.Choice.RLRE, ByteWriter().u16(0).toByteArray())

    fun abort(): ByteArray = Apdu.encode(Apdu.Choice.ABRT, ByteWriter().u16(0).toByteArray())

    fun releaseRequest(): ByteArray = Apdu.encode(Apdu.Choice.RLRQ, ByteWriter().u16(0).toByteArray())
}
