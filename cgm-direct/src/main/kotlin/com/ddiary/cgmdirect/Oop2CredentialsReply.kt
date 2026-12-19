package com.ddiary.cgmdirect

/** Parsed streaming-credentials reply (spec 0008 item 12). */
internal class Oop2CredentialsReply(
    val rowId: Int,
    val nfcUnlockBuffer: ByteArray?,
    val btUnlockBuffer: ByteArray?,
    val btUnlockBufferArray: List<ByteArray>?,
    val deviceName: String,
) {
    override fun toString(): String = "Oop2CredentialsReply(redacted)"
}
