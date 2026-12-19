package com.ddiary.cgmdirect

import java.io.IOException

/** The part of an NFC-V tag the reader needs; fakeable in tests. */
interface TagTransceiver {
    /** The 8-byte tag ID as Android reports it (least significant byte first). */
    val tagId: ByteArray

    @Throws(IOException::class)
    fun transceive(command: ByteArray): ByteArray
}
