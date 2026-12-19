package com.ddiary.platform.background

import kotlinx.coroutines.test.runTest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BoundedWakeLockTest {
    private val source = FakeWakeLockSource()
    private val lock = BoundedWakeLock(source)

    @Test
    fun releasedOnSuccess() = runTest {
        assertEquals(7, lock.withLock("step") { 7 })
        assertEquals(1, source.released)
    }

    @Test
    fun releasedOnFailure() = runTest {
        assertFailsWith<IllegalStateException> { lock.withLock("step") { error("boom") } }
        assertEquals(1, source.released)
    }

    @Test
    fun releasedOnCancellation() = runTest {
        assertFailsWith<CancellationException> { lock.withLock("step") { throw CancellationException("x") } }
        assertEquals(1, source.released)
    }

    @Test
    fun timeoutAboveSixtySecondsIsRejectedBeforeAcquiring() = runTest {
        assertFailsWith<IllegalArgumentException> { lock.withLock("step", 60_001L) {} }
        assertEquals(0, source.acquired)
    }
}
