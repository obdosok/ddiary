package com.ddiary.cgmdirect

/**
 * Transport state of one sensor (ADR 0011 Section 5): never logged, never in a backup.
 * [connectionIndex] is the next unused index; [unlock] holds the login buffers from some index on.
 * [tagId] and [patchInfo] are kept to ask OOP2 for more buffers.
 */
class SensorTransport(
    val serial: SensorSerial,
    val tagId: ByteArray,
    val patchInfo: ByteArray,
    val mac: ByteArray,
    val connectionIndex: Int,
    val unlock: UnlockWindow,
) {
    val unlockBaseIndex: Int get() = unlock.baseIndex
    val unlockBuffers: List<ByteArray> get() = unlock.buffers
    val unlockLimit: Int get() = unlock.limit

    fun loginFor(index: Int): ByteArray? = unlock.loginFor(index)

    fun withIndex(index: Int) = SensorTransport(serial, tagId, patchInfo, mac, index, unlock)

    fun withUnlock(window: UnlockWindow) = SensorTransport(serial, tagId, patchInfo, mac, connectionIndex, window)

    override fun toString(): String = "SensorTransport(redacted)"
}
