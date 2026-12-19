package com.ddiary.cgmdirect

import android.nfc.Tag
import android.nfc.tech.NfcV
import java.io.Closeable
import java.io.IOException

/** A connected [NfcV] tag; [open] is null when the tag has no NfcV technology. */
class NfcVTag private constructor(private val nfcV: NfcV, override val tagId: ByteArray) : TagTransceiver, Closeable {
    @Throws(IOException::class)
    override fun transceive(command: ByteArray): ByteArray = nfcV.transceive(command)

    override fun close() = nfcV.close()

    companion object {
        @Throws(IOException::class)
        fun open(tag: Tag): NfcVTag? = NfcV.get(tag)?.let { nfcV ->
            nfcV.connect()
            NfcVTag(nfcV, tag.id)
        }
    }
}
