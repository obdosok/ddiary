package com.ddiary.cgmdirect

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import java.io.IOException
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

const val CAPTURE_MS = 1_700_000_000_000L
const val PID = 4242

class RecordingLogger : Logger {
    val records = CopyOnWriteArrayList<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }

    val codes: List<String> get() = records.map { it.eventCode.value }

    fun text(): String = records.joinToString("\n") { it.toString() }
}

class FixedClock(var nowMs: Long = CAPTURE_MS) : Clock {
    override fun nowUtcEpochMs(): Long = nowMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

class SeqIds : IdGenerator {
    private var n = 0

    override fun nextId(): String = "id-${++n}"
}

fun testLog(logger: RecordingLogger = RecordingLogger()) = CgmLog(logger, FixedClock(), SeqIds())

/** Tag ID bytes as Android reports them (least significant first); byte 6 is the manufacturer code. */
val TAG_ID = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x07, 0xE0.toByte())
val TAG_SERIAL = SensorSerial.fromTagId(TAG_ID)
val PATCH_BYTES = byteArrayOf(0x9D.toByte(), 0x08, 0x30, 0x01, 0x12, 0x34)

fun syntheticImage(state: Int = 0x03, age: Int = 600, trendNext: Int = 5, historyNext: Int = 3): ByteArray {
    val img = ByteArray(344) { (it * 7).toByte() }
    img[4] = state.toByte()
    img[26] = trendNext.toByte()
    img[27] = historyNext.toByte()
    img[316] = age.toByte()
    img[317] = (age shr 8).toByte()
    Libre2Crc.stamp(img, 0, 24)
    Libre2Crc.stamp(img, 24, 296)
    Libre2Crc.stamp(img, 320, 24)
    return img
}

fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

fun framReplyJson(
    image: ByteArray,
    pid: Int = PID,
    trend: List<Double> = List(16) { 100.5 + it },
    history: List<Double> = List(32) { 90.25 + it },
): String =
    """{"ROW_ID":$pid,"DecodedBuffer":"${b64(image)}","TrendBg":$trend,"HistoricBg":$history}"""

fun credentialsJson(
    pid: Int = PID,
    unlock: ByteArray = byteArrayOf(1, 2),
    login: ByteArray = byteArrayOf(3),
    following: List<ByteArray> = listOf(byteArrayOf(4)),
): String {
    val list = following.joinToString(",") { "\"${b64(it)}\"" }
    return """{"ROW_ID":$pid,"NfcUnlockBuffer":"${b64(unlock)}","BtUnlockBuffer":"${b64(login)}",""" +
        """"BtUnlockBufferArray":[$list],"DeviceName":"ABBOTT"}"""
}

class FakeTag(
    override val tagId: ByteArray = TAG_ID,
    private val patchInfo: ByteArray = PATCH_BYTES,
    private val fram: ByteArray = ByteArray(344) { it.toByte() },
    private val macReply: ByteArray = byteArrayOf(0, 6, 5, 4, 3, 2, 1),
) : TagTransceiver {
    val commands = mutableListOf<ByteArray>()
    var failOn: ((ByteArray) -> Boolean)? = null
    var failMessage = "tag lost"

    override fun transceive(command: ByteArray): ByteArray {
        commands += command
        if (failOn?.invoke(command) == true) throw IOException(failMessage)
        return when (command[1].toInt() and 0xFF) {
            0xA1 -> if (command.size == 3) byteArrayOf(0) + patchInfo else macReply
            else -> {
                val first = command[2].toInt() and 0xFF
                val count = (command[3].toInt() and 0xFF) + 1
                byteArrayOf(0) + fram.copyOfRange(first * 8, (first + count) * 8)
            }
        }
    }
}

class FakeChannel : Oop2Channel {
    private val listeners = mutableListOf<Pair<String, (String?) -> Unit>>()
    val sent = mutableListOf<Pair<String, Map<String, Any>>>()
    var listenCount = 0
    var onSend: (String, (String?) -> Unit) -> Unit = { _, _ -> }

    val activeListeners: Int get() = synchronized(listeners) { listeners.size }

    override fun listen(action: String, onJson: (String?) -> Unit): AutoCloseable {
        val entry = action to onJson
        synchronized(listeners) { listeners += entry }
        listenCount++
        return AutoCloseable { synchronized(listeners) { listeners -= entry } }
    }

    override fun send(action: String, extras: Map<String, Any>) {
        sent += action to extras
        val reply = synchronized(listeners) { listeners.firstOrNull() }?.second ?: { _: String? -> }
        onSend(action, reply)
    }
}

class FakePinStore(var value: String? = null) : Oop2PinStore {
    var failRead = false
    var failWrite = false

    override fun pinned(): String? = if (failRead) throw IOException("read") else value

    override fun pin(digest: String) {
        if (failWrite) throw IOException("write")
        value = digest
    }
}

class FakeSignature(var digest: String? = "aa11") : Oop2Signature {
    override fun currentDigest(): String? = digest
}

class FakeTransportStore : SensorTransportStore {
    var stored: SensorTransport? = null
    var failLoad = false
    var failSave = false

    override fun load(): SensorTransport? = if (failLoad) throw IOException("load") else stored

    override fun save(transport: SensorTransport) {
        if (failSave) throw IOException("save")
        stored = transport
    }

    override fun clear() {
        stored = null
    }
}

/** The anchor of the test transport: sensor minute 700 at the capture time of the first packet. */
val TEST_ANCHOR = LastScan(ageMinutes = 700, captureTimeUtcMs = CAPTURE_MS)

fun bleReplyJson(pid: Int = PID, trend: List<Double>? = listOf(123.456, 120.0), timestamp: Long? = null): String {
    val parts = mutableListOf("\"ROW_ID\":$pid", "\"DecodedBuffer\":\"AAAA\"", "\"PatchUid\":\"AAAA\"")
    trend?.let { parts += "\"TrendBg\":${it.joinToString(",", "[", "]")}" }
    timestamp?.let { parts += "\"com.eveningoutpost.dexdrip.Extras.TIMESTAMP\":$it" }
    return "{${parts.joinToString(",")}}"
}

class FakeWakeLock : StreamWakeLock {
    var held = false
    var failWith: RuntimeException? = null

    override suspend fun withLock(tag: String, timeoutMs: Long, block: suspend () -> Unit) {
        failWith?.let { throw it }
        held = true
        try {
            block()
        } finally {
            held = false
        }
    }
}

fun testTransport(
    index: Int = 5,
    base: Int = 0,
    buffers: List<ByteArray> = List(2000) { byteArrayOf(it.toByte(), 9) },
    anchor: LastScan? = TEST_ANCHOR,
) = SensorTransport(
    serial = TAG_SERIAL,
    tagId = TAG_ID,
    patchInfo = PATCH_BYTES,
    mac = byteArrayOf(1, 2, 3, 4, 5, 6),
    connectionIndex = index,
    unlock = UnlockWindow(base, buffers),
).withAnchor(anchor)
