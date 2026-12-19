package com.ddiary.cgmdirect

import com.ddiary.common.Clock
import kotlinx.coroutines.test.TestCoroutineScheduler

/** Wall clock that follows the virtual time of a test and can be skewed to model a sleeping process. */
class VirtualClock(private val scheduler: TestCoroutineScheduler, var skewMs: Long = 0) : Clock {
    override fun nowUtcEpochMs(): Long = CAPTURE_MS + scheduler.currentTime + skewMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

class FakeGattLink(val events: (BleEvent) -> Unit) : GattLink {
    val commands = mutableListOf<String>()
    var login: ByteArray? = null

    override fun connect(autoConnect: Boolean) {
        commands += if (autoConnect) "auto" else "direct"
    }

    var armed: ByteArray? = null

    override fun armLogin(buffer: ByteArray?) {
        armed = buffer
    }

    override fun writeLogin(buffer: ByteArray) {
        commands += "login"
        login = buffer
    }

    override fun enableNotifications() {
        commands += "notify"
    }

    override fun disconnect() {
        commands += "disconnect"
    }

    override fun close() {
        commands += "close"
    }

    fun sendPacket(packet: ByteArray) {
        events(BleEvent.FragmentReceived(packet.copyOfRange(0, 20)))
        events(BleEvent.FragmentReceived(packet.copyOfRange(20, 38)))
        events(BleEvent.FragmentReceived(packet.copyOfRange(38, 46)))
    }
}

class RecordingSink : DirectCgmSink {
    val events = mutableListOf<DirectCgmEvent>()
    var failOnce: RuntimeException? = null

    override fun accept(event: DirectCgmEvent) {
        failOnce?.let { failOnce = null; throw it }
        events += event
    }

    inline fun <reified T : DirectCgmEvent> all(): List<T> = events.filterIsInstance<T>()
}
