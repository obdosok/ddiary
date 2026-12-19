package com.ddiary.platform.nfcpen.transport

import android.nfc.tech.IsoDep

internal class IsoDepLink(private val isoDep: IsoDep) : PenLink {
    override fun connect() = isoDep.connect()

    override fun setTimeoutMs(millis: Int) {
        isoDep.timeout = millis
    }

    override fun transceive(command: ByteArray): ByteArray = isoDep.transceive(command)

    override fun close() = isoDep.close()
}
