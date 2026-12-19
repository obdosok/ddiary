package com.ddiary.cgmdirect

/** A streaming-credentials request for the sensor's next connection index (spec 0008 item 11). */
class CredentialsRequest(
    val serial: SensorSerial,
    val tagId: ByteArray,
    val patchInfo: PatchInfo,
    val connectionIndex: Int,
)
