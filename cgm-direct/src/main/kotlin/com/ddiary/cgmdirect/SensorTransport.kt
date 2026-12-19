package com.ddiary.cgmdirect

/**
 * Transport state of one sensor (ADR 0011 Section 5): never logged, never in a backup.
 * [connectionIndex] is the next unused index; [unlock] holds the login buffers from some index on.
 * [tagId] and [patchInfo] are kept to ask OOP2 for more buffers; [anchor] is the last accepted NFC scan
 * of this sensor, which dates BLE packets (spec 0008 item 11), absent when none was accepted.
 */
class SensorTransport(
    val serial: SensorSerial,
    val tagId: ByteArray,
    val patchInfo: ByteArray,
    val mac: ByteArray,
    val connectionIndex: Int,
    val unlock: UnlockWindow,
) {
    var anchor: LastScan? = null
        private set

    val unlockBaseIndex: Int get() = unlock.baseIndex
    val unlockBuffers: List<ByteArray> get() = unlock.buffers
    val unlockLimit: Int get() = unlock.limit

    fun loginFor(index: Int): ByteArray? = unlock.loginFor(index)

    fun withIndex(index: Int) = copy(connectionIndex = index)

    fun withUnlock(window: UnlockWindow) = copy(unlock = window)

    fun withAnchor(scan: LastScan?) = copy(anchor = scan)

    private fun copy(
        connectionIndex: Int = this.connectionIndex,
        unlock: UnlockWindow = this.unlock,
        anchor: LastScan? = this.anchor,
    ) =
        SensorTransport(serial, tagId, patchInfo, mac, connectionIndex, unlock).also { it.anchor = anchor }

    override fun toString(): String = "SensorTransport(redacted)"
}
