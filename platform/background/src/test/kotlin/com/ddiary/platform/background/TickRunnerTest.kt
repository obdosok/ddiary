package com.ddiary.platform.background

import kotlinx.coroutines.test.runTest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TickRunnerTest {
    private val logger = RecordingLogger()
    private val clock = FakeClock()
    private val alarm = FakeAlarm()
    private val lock = FakeWakeLockSource()

    private var enabled = true

    private fun runner(jobs: List<BackgroundJob>, source: WakeLockSource = lock) = TickRunner(
        jobs = { jobs },
        wakeLock = BoundedWakeLock(source),
        failures = FailureLogger(logger, clock, FakeIdGenerator()),
        scheduler = TickScheduler({ jobs }, alarm, clock),
        isEnabled = { enabled },
    )

    @Test
    fun successRunsEveryJobReleasesTheLockAndRearmsFromTheShortestInterval() = runTest {
        val a = FakeJob(maxTickIntervalMs = 300_000L)
        val b = FakeJob(maxTickIntervalMs = 90_000L)
        runner(listOf(a, b)).runTick()

        assertEquals(1, a.ticks)
        assertEquals(1, b.ticks)
        assertEquals(1, lock.acquired)
        assertEquals(1, lock.released)
        assertEquals(60_000L, lock.lastTimeoutMs)
        assertEquals(listOf(TickPlan(clock.epochMs + 90_000L, exact = true)), alarm.scheduled)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun failingJobIsLoggedOnceAndTheOthersAndTheNextTickStillRun() = runTest {
        val failing = FakeJob(onTickAction = { throw IllegalStateException("glucose 123") })
        val after = FakeJob()
        runner(listOf(failing, after)).runTick()

        assertEquals(1, after.ticks)
        assertEquals(1, lock.released)
        assertEquals(1, alarm.scheduled.size)
        val record = logger.records.single()
        assertEquals("background.job_failed", record.eventCode.value)
        assertEquals("trace-1", record.traceId.value)
    }

    @Test
    fun failureRecordCarriesNoMessage() = runTest {
        runner(listOf(FakeJob(onTickAction = { throw IllegalStateException("glucose 123") }))).runTick()

        val record = logger.records.single()
        assertTrue("glucose" !in record.toString())
        assertTrue("123" !in record.toString())
    }

    @Test
    fun cancellationIsRethrownAfterReleasingTheLockAndRearming() = runTest {
        val cancelled = FakeJob(onTickAction = { throw CancellationException("stop") })
        val next = FakeJob()

        assertFailsWith<CancellationException> { runner(listOf(cancelled, next)).runTick() }

        assertEquals(0, next.ticks)
        assertEquals(1, lock.released)
        assertEquals(1, alarm.scheduled.size)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun unexpectedFailureOutsideAJobIsLoggedOnceAndTheNextTickIsArmed() = runTest {
        val job = FakeJob()
        runner(listOf(job), FakeWakeLockSource(failAcquire = IllegalStateException("no power service")))
            .runTick()

        assertEquals(0, job.ticks)
        assertEquals("background.tick_failed", logger.records.single().eventCode.value)
        assertEquals(1, alarm.scheduled.size)
    }

    @Test
    fun noActiveJobCancelsTheAlarmInsteadOfArming() = runTest {
        runner(emptyList()).runTick()

        assertTrue(alarm.scheduled.isEmpty())
        assertEquals(1, alarm.cancelCount)
        assertNull(logger.records.firstOrNull())
    }

    @Test
    fun inexactPlanWhenExactAlarmsAreNotAllowed() = runTest {
        alarm.exactAllowed = false
        runner(listOf(FakeJob())).runTick()

        assertEquals(false, alarm.scheduled.single().exact)
    }

    @Test
    fun settingTurnedOffDuringTheTickLeavesNoAlarmArmed() = runTest {
        val job = FakeJob(onTickAction = { enabled = false })
        runner(listOf(job)).runTick()

        assertEquals(1, job.ticks)
        assertTrue(alarm.scheduled.isEmpty())
        assertEquals(1, alarm.cancelCount)
    }

    private fun entry(revives: MutableList<Unit>, jobs: List<BackgroundJob>, reviveFailure: Throwable? = null) =
        TickEntry(
            isEnabled = { enabled },
            cancelTicks = { alarm.cancel() },
            revive = {
                revives += Unit
                reviveFailure?.let { throw it }
            },
            failures = FailureLogger(logger, clock, FakeIdGenerator()),
            runner = runner(jobs),
        )

    @Test
    fun tickWithTheSettingOffRunsNoJobAndCancelsTheAlarm() = runTest {
        enabled = false
        val job = FakeJob()
        val revives = mutableListOf<Unit>()
        entry(revives, listOf(job)).run()

        assertEquals(0, job.ticks)
        assertEquals(0, revives.size)
        assertEquals(0, lock.acquired)
        assertTrue(alarm.scheduled.isEmpty())
        assertEquals(1, alarm.cancelCount)
    }

    @Test
    fun tickWithTheSettingOnRevivesTheServiceOnceThenRunsJobs() = runTest {
        val job = FakeJob()
        val revives = mutableListOf<Unit>()
        entry(revives, listOf(job)).run()

        assertEquals(1, revives.size)
        assertEquals(1, job.ticks)
        assertEquals(1, alarm.scheduled.size)
    }

    @Test
    fun failedReviveIsLoggedAndTheJobsStillRun() = runTest {
        val job = FakeJob()
        entry(mutableListOf(), listOf(job), IllegalStateException("not allowed")).run()

        assertEquals(1, job.ticks)
        assertEquals("background.revive_failed", logger.records.single().eventCode.value)
    }
}
