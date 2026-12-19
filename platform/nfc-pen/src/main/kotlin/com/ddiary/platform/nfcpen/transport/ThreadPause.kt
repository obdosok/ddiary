package com.ddiary.platform.nfcpen.transport

import java.io.InterruptedIOException

internal object ThreadPause : Pause {
    override fun pause(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException(interrupted.javaClass.simpleName)
        }
    }
}
