package com.ddiary.cgmdirect

/** One FRAM decode request (spec 0008 item 11); [previous] is the last accepted scan of the same serial, if known. */
class FramRequest(
    val serial: SensorSerial,
    val tagId: ByteArray,
    val patchInfo: PatchInfo,
    val fram: ByteArray,
    val captureTimeUtcMs: Long,
    val previous: LastScan?,
)
