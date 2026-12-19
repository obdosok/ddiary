package com.ddiary.platform.nfcpen.transport

import java.io.InterruptedIOException
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ThreadPauseTest {
    @Test
    fun sleepsWithoutError() {
        ThreadPause.pause(1)
    }

    @Test
    fun interruptedSleepKeepsTheInterruptFlagAndFailsAsAnIoError() {
        Thread.currentThread().interrupt()
        try {
            assertFailsWith<InterruptedIOException> { ThreadPause.pause(1_000) }
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }
}
