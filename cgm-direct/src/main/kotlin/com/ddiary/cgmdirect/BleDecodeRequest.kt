package com.ddiary.cgmdirect

/** One BLE packet decode request (spec 0008 item 11); [previous] is the last accepted minute of this serial. */
class BleDecodeRequest(
    val serial: SensorSerial,
    val tagId: ByteArray,
    val packet: ByteArray,
    val captureTimeUtcMs: Long,
    val previous: LastScan?,
)
