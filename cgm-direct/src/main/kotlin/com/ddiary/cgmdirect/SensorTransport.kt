package com.ddiary.cgmdirect

/** Transport state of one sensor (ADR 0011 Section 5): never logged, never in a backup. */
class SensorTransport(
    val serial: SensorSerial,
    val mac: ByteArray,
    val connectionIndex: Int,
    val unlockBuffers: List<ByteArray>,
) {
    override fun toString(): String = "SensorTransport(redacted)"
}
