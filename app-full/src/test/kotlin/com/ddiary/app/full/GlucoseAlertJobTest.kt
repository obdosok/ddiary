package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.Severity
import com.ddiary.diary.DataChange
import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind
import com.ddiary.insights.AlertParams
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class GlucoseAlertJobTest {
    private val changes = MutableSharedFlow<DataChange>()
    private val applied = Channel<AlertCommand>(Channel.UNLIMITED)
    private val logged = mutableListOf<LogRecord>()
    private var subscribed = 0
    private var failNotifier = false
    private var failRuns = 0
    private var command: AlertCommand = AlertCommand.Clear(AlertKind.LOW)
    private val hypo = HypoAlertState()
    private val scope = CoroutineScope(Dispatchers.Default + Job())

    private val failures = AlertFailureLog(
        logger = object : Logger {
            override fun log(record: LogRecord) {
                synchronized(logged) { logged += record }
            }
        },
        clock = object : Clock {
            override fun nowUtcEpochMs() = 1L

            override fun currentUtcOffsetSeconds() = 0
        },
        ids = object : IdGenerator {
            override fun nextId() = "trace-1"
        },
    )

    private fun job(): GlucoseAlertJob = GlucoseAlertJob(
        changes = changes,
        alerts = ::runAlerts,
        notifier = {
            if (failNotifier) error("notify failed with value 54")
            applied.trySend(it)
        },
        failures = failures,
        restartDelayMs = 10L,
        hypoAlert = hypo,
    )

    private fun runAlerts(input: Flow<Unit>): Flow<AlertCommand> = flow {
        subscribed++
        if (failRuns > 0) {
            failRuns--
            error("read failed with value 54")
        }
        emitAll(input.transform { emit(command) })
    }

    private suspend fun awaitSubscribers() = withTimeout(5_000) {
        changes.subscriptionCount.first { it > 0 }
    }

    @Test
    fun glucoseAndMealChangesAndTicksTriggerOneRunEachAndOtherKindsAreIgnored() = runBlocking {
        val job = job()
        job.onStart(scope)
        awaitSubscribers()

        changes.emit(DataChange.INSULIN)
        changes.emit(DataChange.SETTINGS)
        changes.emit(DataChange.MEAL)
        withTimeout(5_000) { applied.receive() }
        changes.emit(DataChange.GLUCOSE)
        withTimeout(5_000) { applied.receive() }
        job.onTick()
        withTimeout(5_000) { applied.receive() }

        assertTrue(applied.tryReceive().isFailure)
        assertEquals(1, subscribed)
        scope.cancel()
    }

    @Test
    fun startingTwiceCollectsTheUseCaseOnlyOnce() = runBlocking {
        val job = job()
        job.onStart(scope)
        job.onStart(scope)
        awaitSubscribers()

        job.onTick()
        withTimeout(5_000) { applied.receive() }

        assertEquals(1, subscribed)
        assertEquals(1, changes.subscriptionCount.value)
        assertTrue(applied.tryReceive().isFailure)
        scope.cancel()
    }

    @Test
    fun aFailingNotifierIsLoggedOncePerCommandWithATraceIdAndNoValue() = runBlocking {
        failNotifier = true
        val job = job()
        job.onStart(scope)
        awaitSubscribers()

        job.onTick()
        withTimeout(5_000) { while (synchronized(logged) { logged.isEmpty() }) kotlinx.coroutines.delay(10) }
        failNotifier = false
        job.onTick()
        withTimeout(5_000) { applied.receive() }

        val record = synchronized(logged) { logged.single() }
        assertEquals("alerts.post_failed", record.eventCode.value)
        assertEquals("trace-1", record.traceId.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(1, subscribed)
        scope.cancel()
    }

    @Test
    fun aFailingRunIsLoggedAndTheRestartEvaluatesWithoutWaitingForATick() = runBlocking {
        failRuns = 1
        val job = job()
        job.onStart(scope)

        // No tick is sent: the restart after the failed run evaluates on its own.
        withTimeout(5_000) { applied.receive() }

        assertEquals(2, subscribed)
        assertEquals("alerts.run_failed", synchronized(logged) { logged.single() }.eventCode.value)
        scope.cancel()
    }

    @Test
    fun cancellationStopsTheJobWithoutALogLine() = runBlocking {
        val job = job()
        job.onStart(scope)
        awaitSubscribers()

        scope.cancel()
        withTimeout(5_000) { changes.subscriptionCount.first { it == 0 } }

        assertTrue(synchronized(logged) { logged.isEmpty() })
    }

    @Test
    fun theTickIntervalDoesNotShortenTheCadence() {
        assertTrue(job().maxTickIntervalMs >= 5 * 60_000L + 30_000L)
    }

    @Test
    fun aDeliveredLowPostMakesTheHypoAlertActiveAndAClearEndsIt() = runBlocking {
        command = AlertCommand.Post(AlertKind.LOW, AlertParams.NoData(1L, 1L), 3L)
        val job = job()
        job.onStart(scope)
        awaitSubscribers()

        job.onTick()
        withTimeout(5_000) { applied.receive() }
        assertTrue(hypo.isActive)

        command = AlertCommand.Clear(AlertKind.LOW)
        job.onTick()
        withTimeout(5_000) { applied.receive() }
        assertEquals(false, hypo.isActive)
        scope.cancel()
    }

    @Test
    fun aPostThatFailedToDeliverDoesNotMakeTheHypoAlertActive() = runBlocking {
        failNotifier = true
        command = AlertCommand.Post(AlertKind.LOW, AlertParams.NoData(1L, 1L), 3L)
        val job = job()
        job.onStart(scope)
        awaitSubscribers()

        job.onTick()
        withTimeout(5_000) { while (synchronized(logged) { logged.isEmpty() }) kotlinx.coroutines.delay(10) }

        assertEquals(false, hypo.isActive)
        scope.cancel()
    }
}
