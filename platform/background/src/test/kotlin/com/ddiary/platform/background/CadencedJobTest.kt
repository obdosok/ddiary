package com.ddiary.platform.background

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class CadencedJobTest {
    private val clock = FakeClock(10_000_000L)
    private var newest: Long? = null
    private var pollCount = 0
    private var afterCount = 0
    private var failPoll = false
    private var arrives: (() -> Long?)? = null

    private fun job() = CadencedJob(
        clock = clock,
        poll = {
            pollCount++
            arrives?.invoke()?.let { newest = it }
            check(!failPoll) { "boom" }
        },
        newestReadingMs = { newest },
        afterPoll = { afterCount++ },
    )

    @Test
    fun startsWithAOneMinuteWait() {
        assertEquals(60_000L, job().maxTickIntervalMs)
    }

    @Test
    fun newReadingSchedulesTheNextGridPoint() = runTest {
        val job = job()
        arrives = { clock.epochMs - 5_000L }
        job.onTick()

        assertEquals(5 * 60_000L + 25_000L, job.maxTickIntervalMs)
        assertEquals(1, afterCount)
    }

    @Test
    fun emptyTicksRetryFourTimesThenBackOffAndDataResetsIt() = runTest {
        val job = job()
        newest = clock.epochMs - 7 * 60_000L
        job.onTick()
        assertEquals(60_000L, job.maxTickIntervalMs)
        repeat(3) { job.onTick() }
        assertEquals(60_000L, job.maxTickIntervalMs)
        job.onTick()
        assertEquals(5 * 60_000L, job.maxTickIntervalMs)

        arrives = { clock.epochMs }
        job.onTick()
        assertEquals(5 * 60_000L + 30_000L, job.maxTickIntervalMs)
    }

    @Test
    fun noReadingAtAllWaitsFiveMinutes() = runTest {
        val job = job()
        job.onTick()

        assertEquals(5 * 60_000L, job.maxTickIntervalMs)
    }

    @Test
    fun failingPollStillAdvancesTheCadenceAndRethrows() = runTest {
        val job = job()
        newest = clock.epochMs - 7 * 60_000L
        failPoll = true

        assertFailsWith<IllegalStateException> { job.onTick() }

        assertEquals(60_000L, job.maxTickIntervalMs)
        assertEquals(0, afterCount)
    }
}
