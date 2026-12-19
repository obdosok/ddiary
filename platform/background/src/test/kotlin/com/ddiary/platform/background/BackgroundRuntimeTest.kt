package com.ddiary.platform.background

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackgroundRuntimeTest {
    private val logger = RecordingLogger()
    private val alarm = FakeAlarm()
    private val shown = mutableListOf<Pair<Int, OngoingNotification>>()

    private fun TestScope.runtime(setup: BackgroundSetup, scope: CoroutineScope = this.backgroundScope) =
        BackgroundRuntime(
            setup = setup,
            host = { mask, content -> shown += mask to content },
            scheduler = TickScheduler({ JobSelection.activeJobs(setup) }, alarm, FakeClock()),
            failures = FailureLogger(logger, FakeClock(), FakeIdGenerator()),
            scope = scope,
        )

    @Test
    fun startEntersForegroundWithInitialContentStartsJobsAndArmsTheAlarm() = runTest {
        val job = FakeJob()
        val content = FakeContent()
        runtime(testSetup(listOf(job), logger, content)).start()

        assertEquals(ForegroundType.SPECIAL_USE.serviceTypeFlag, shown.single().first)
        assertEquals(content.initial, shown.single().second)
        assertNotNull(job.startScope)
        assertEquals(1, alarm.scheduled.size)
    }

    @Test
    fun contentUpdatesAreRenderedWithTheCurrentTypeMask() = runTest(StandardTestDispatcher()) {
        val content = FakeContent()
        runtime(testSetup(listOf(FakeJob()), logger, content)).start()
        testScheduler.runCurrent()
        val update = OngoingNotification("5.6", "12:05", true, "ddiary")
        content.flow.emit(update)
        testScheduler.runCurrent()

        assertEquals(update, shown.last().second)
        assertEquals(2, shown.size)
    }

    @Test
    fun longLivedJobScopeIsCancelledOnStopAndTheAlarmIsCancelled() = runTest {
        val job = FakeJob()
        val scope = CoroutineScope(Job())
        runtime(testSetup(listOf(job), logger), scope).also { it.start() }.stop()

        assertTrue(job.startScope!!.coroutineContext[Job]!!.isCancelled)
        assertEquals(1, alarm.cancelCount)
    }

    @Test
    fun typeWithoutPermissionIsLeftOutAndItsJobDoesNotStart() = runTest {
        val ble = FakeJob(foregroundTypes = setOf(ForegroundType.CONNECTED_DEVICE))
        var granted = false
        val setup = testSetup(listOf(ble), logger, isTypeAllowed = { granted })
        val runtime = runtime(setup)

        runtime.start()
        assertEquals(ForegroundType.SPECIAL_USE.serviceTypeFlag, shown.last().first)
        assertNull(ble.startScope)
        assertTrue(alarm.scheduled.isEmpty())

        granted = true
        runtime.start()
        assertEquals(
            ForegroundType.SPECIAL_USE.serviceTypeFlag or ForegroundType.CONNECTED_DEVICE.serviceTypeFlag,
            shown.last().first,
        )
        assertNotNull(ble.startScope)
    }

    @Test
    fun startingAgainDoesNotStartAJobTwice() = runTest {
        val starts = mutableListOf<Int>()
        val job = object : BackgroundJob by FakeJob() {
            override fun onStart(scope: CoroutineScope) {
                starts += 1
            }
        }
        val runtime = runtime(testSetup(listOf(job), logger))
        runtime.start()
        runtime.start()

        assertEquals(1, starts.size)
    }

    @Test
    fun failingJobStartIsLoggedOnceAndOtherJobsStill() = runTest {
        val failing = FakeJob(onStartFailure = IllegalStateException("x"))
        val other = FakeJob()
        runtime(testSetup(listOf(failing, other), logger)).start()

        assertNotNull(other.startScope)
        assertEquals("background.job_start_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun failingContentFlowIsLoggedOnce() = runTest(StandardTestDispatcher()) {
        val content = object : OngoingNotificationContent {
            override val initial = OngoingNotification("t", "x", false, "ddiary")
            override val updates: Flow<OngoingNotification> = flow { error("boom") }
        }
        runtime(testSetup(listOf(FakeJob()), logger, content)).start()
        testScheduler.runCurrent()

        assertEquals("background.content_failed", logger.records.single().eventCode.value)
        assertFalse(shown.size > 1)
    }
}
