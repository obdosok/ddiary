package com.ddiary.cgmdirect

/**
 * One BLE packet decode request (spec 0008 items 11-12). [anchor] is the last accepted NFC scan of
 * the serial and dates the packet; [previous] is the last accepted minute of this serial.
 */
class BleDecodeRequest(
    val serial: SensorSerial,
    val tagId: ByteArray,
    val packet: ByteArray,
    val captureTimeUtcMs: Long,
    val anchor: LastScan,
    val previous: LastScan?,
)
