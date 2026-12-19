package com.ddiary.platform.background

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

internal class FakeClock(var epochMs: Long = 1_000_000L) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal class FakeIdGenerator(private var next: Int = 1) : IdGenerator {
    override fun nextId(): String = "trace-${next++}"
}

internal class RecordingLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}

internal class FakeAlarm(var exactAllowed: Boolean = true) : AlarmScheduler {
    val scheduled = mutableListOf<TickPlan>()
    var cancelCount = 0

    override fun canScheduleExact(): Boolean = exactAllowed

    override fun schedule(plan: TickPlan) {
        scheduled += plan
    }

    override fun cancel() {
        cancelCount++
    }
}

internal class FakeWakeLockSource(private val failAcquire: Throwable? = null) : WakeLockSource {
    var acquired = 0
    var released = 0
    var lastTimeoutMs = 0L

    override fun acquire(tag: String, timeoutMs: Long): WakeLockHandle {
        failAcquire?.let { throw it }
        acquired++
        lastTimeoutMs = timeoutMs
        return WakeLockHandle { released++ }
    }
}

internal class FakeJob(
    override val maxTickIntervalMs: Long = 300_000L,
    override val foregroundTypes: Set<ForegroundType> = setOf(ForegroundType.SPECIAL_USE),
    private val onTickAction: suspend () -> Unit = {},
    private val onStartFailure: Throwable? = null,
) : BackgroundJob {
    var ticks = 0
    var startScope: CoroutineScope? = null

    override suspend fun onTick() {
        ticks++
        onTickAction()
    }

    override fun onStart(scope: CoroutineScope) {
        startScope = scope
        onStartFailure?.let { throw it }
    }
}

internal class FakeContent(
    override val initial: OngoingNotification = OngoingNotification("ddiary", "waiting", true, "ddiary"),
) : OngoingNotificationContent {
    val flow = MutableSharedFlow<OngoingNotification>(extraBufferCapacity = 8)
    override val updates: Flow<OngoingNotification> = flow
}

internal fun testSetup(
    jobs: List<BackgroundJob>,
    logger: RecordingLogger = RecordingLogger(),
    content: OngoingNotificationContent = FakeContent(),
    isTypeAllowed: (ForegroundType) -> Boolean = { true },
) = BackgroundSetup(
    jobs = jobs,
    content = content,
    channelName = "Background updates",
    logger = logger,
    clock = FakeClock(),
    ids = FakeIdGenerator(),
    isTypeAllowed = isTypeAllowed,
)
