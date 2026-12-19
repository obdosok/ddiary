package com.ddiary.platform.nfcpen.transport

import java.io.IOException

/** The tag connection as the session sees it; every method may throw [IOException] when the tag is lost. */
internal interface PenLink {
    fun connect()

    fun setTimeoutMs(millis: Int)

    fun transceive(command: ByteArray): ByteArray

    fun close()
}

/** Waits between retries; a seam so tests never sleep. */
internal fun interface Pause {
    fun pause(millis: Long)
}
