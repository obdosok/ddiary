package com.ddiary.app.full

import com.ddiary.cgmdirect.CgmLog
import com.ddiary.cgmdirect.Oop2Channel
import com.ddiary.cgmdirect.Oop2PinStore
import com.ddiary.cgmdirect.Oop2Signature
import com.ddiary.cgmdirect.SensorSerial
import com.ddiary.cgmdirect.SensorTransport
import com.ddiary.cgmdirect.SensorTransportStore
import com.ddiary.cgmdirect.UnlockWindow
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.dataf.ReadingOrigin
import com.ddiary.dataf.SensorReading
import com.ddiary.dataf.SensorReadingRepository
import com.ddiary.dataf.SensorSession
import com.ddiary.dataf.SensorSessionRepository
import com.ddiary.domain.EventTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class CgmTestClock(var nowMs: Long = 1_800_000_000_000L) : Clock {
    override fun nowUtcEpochMs(): Long = nowMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal object ZeroOffsets : LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int = 0
}

internal class CgmTestLogger : Logger {
    val codes = mutableListOf<String>()

    override fun log(record: LogRecord) {
        codes += record.eventCode.value
    }
}

internal class CgmTestIds : IdGenerator {
    private var next = 0

    override fun nextId(): String = "id-${next++}"
}

internal fun cgmLog(clock: Clock, logger: Logger = CgmTestLogger()) = CgmLog(logger, clock, CgmTestIds())

internal class FakeOop2Channel : Oop2Channel {
    override fun listen(action: String, onJson: (String?) -> Unit): AutoCloseable = AutoCloseable { }

    override fun send(action: String, extras: Map<String, Any>) = Unit
}

internal class FakeOop2Signature(var digest: String? = "aa") : Oop2Signature {
    override fun currentDigest(): String? = digest
}

internal class FakeOop2PinStore(var pinned: String? = null) : Oop2PinStore {
    override fun pinned(): String? = pinned

    override fun pin(digest: String) {
        pinned = digest
    }
}

internal class FakeTransportStore(var stored: SensorTransport? = null) : SensorTransportStore {
    var loads = 0

    override fun load(): SensorTransport? {
        loads++
        return stored
    }

    override fun save(transport: SensorTransport) {
        stored = transport
    }

    override fun clear() {
        stored = null
    }
}

internal val TEST_TAG_ID = byteArrayOf(1, 2, 3, 4, 5, 6, 0x07, 0xE0.toByte())

internal fun testSerial(): SensorSerial = SensorSerial.fromTagId(TEST_TAG_ID)

internal fun testTransport() = SensorTransport(
    serial = testSerial(),
    tagId = TEST_TAG_ID,
    patchInfo = ByteArray(6),
    mac = ByteArray(6) { it.toByte() },
    connectionIndex = 0,
    unlock = UnlockWindow(0, List(4) { ByteArray(8) }),
)

internal class FakeSessions : SensorSessionRepository {
    private val current = MutableStateFlow<SensorSession?>(null)
    val ended = mutableListOf<String>()

    override suspend fun startOrResume(serial: String, family: String, startedAt: EventTime): SensorSession =
        current.value?.takeIf { it.serial == serial }
            ?: SensorSession("session-$serial", serial, family, startedAt, null, "started", 0L)
                .also { current.value = it }

    override suspend fun updateState(serial: String, state: String, at: EventTime) {
        current.value = current.value?.takeIf { it.serial == serial }?.copy(state = state) ?: return
    }

    override suspend fun end(serial: String, at: EventTime) {
        ended += serial
        current.value = null
    }

    override fun observeCurrent(): Flow<SensorSession?> = current

    fun observeCurrentValue(): SensorSession? = current.value

    /** Lets a test start the same serial's session again as if it had begun anew. */
    fun resetFor(serial: String) {
        if (current.value?.serial == serial) current.value = null
    }

    override suspend fun findBySerial(serial: String): SensorSession? = current.value?.takeIf { it.serial == serial }
}

internal class FakeReadings : SensorReadingRepository {
    val stored = mutableMapOf<Pair<String, Int>, SensorReading>()

    override suspend fun upsertAll(serial: String, readings: List<SensorReading>) {
        for (reading in readings) {
            val key = serial to reading.sensorMinute
            val old = stored[key]
            if (old == null || reading.origin.ordinal < old.origin.ordinal) stored[key] = reading
        }
    }

    override suspend fun readBetween(serial: String, fromUtcMs: Long, toUtcMs: Long): List<SensorReading> =
        stored.filterKeys { it.first == serial }.values
            .filter { it.time.utcEpochMs in fromUtcMs until toUtcMs }
            .sortedBy { it.time.utcEpochMs }

    override suspend fun latest(serial: String): SensorReading? =
        stored.filterKeys { it.first == serial }.values.maxByOrNull { it.time.utcEpochMs }

    fun origins(): Map<Int, ReadingOrigin> = stored.entries.associate { it.key.second to it.value.origin }
}
