package com.ddiary.cgmdirect

import com.ddiary.common.Clock
import com.ddiary.common.Severity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException

private const val CODE_STORE_FAILED = "cgm_direct.stream_store_failed"
private const val CODE_REFRESH_FAILED = "cgm_direct.stream_refresh_failed"
private const val REFRESH_RETRY_MS = 60_000L

/** Collaborators of a [StreamSession] that are not the app's parts. */
internal class StreamEnv(
    val clock: Clock,
    val log: CgmLog,
    val wakeLock: StreamWakeLock,
    val workDispatcher: CoroutineDispatcher,
)

/**
 * One run of the BLE session of a stored sensor: [BleSessionMachine] decides, this class feeds it
 * events from one loop and executes its commands (spec 0008 items 13-18). It is cancelled with the
 * service scope and then closes the link and releases the wake lock.
 */
internal class StreamSession(
    private val parts: StreamParts,
    private var transport: SensorTransport,
    private val env: StreamEnv,
) {
    private val inbox = Channel<StreamInput>(Channel.UNLIMITED)
    private val machine = BleSessionMachine(env.clock, PacketAssembler(env.clock))
    private val link = parts.linkFactory(transport.mac) { inbox.trySend(StreamInput.Radio(it)) }
    private val decoder = PacketDecoder(parts, transport, env.log, env.workDispatcher)
    private val trace = BleCycleTrace()
    private lateinit var scope: CoroutineScope
    private lateinit var timers: StreamTimers
    private lateinit var wakeLock: WakeLockKeeper

    /** Asks the loop to run timers that are overdue; safe from any thread. */
    fun nudge() {
        inbox.trySend(StreamInput.Tick)
    }

    suspend fun run() = coroutineScope {
        scope = this
        timers = StreamTimers(this, env.clock, inbox)
        wakeLock = WakeLockKeeper(this, env.wakeLock, env.log)
        launch { decoder.run() }
        try {
            execute(machine.onEvent(BleEvent.Start(transport.connectionIndex, transport.unlockLimit)))
            for (input in inbox) handle(input)
        } finally {
            withContext(NonCancellable) { execute(machine.onEvent(BleEvent.Stop)) }
            wakeLock.release()
        }
    }

    private fun handle(input: StreamInput) {
        when (input) {
            is StreamInput.Radio -> {
                trace.observe(input.event)
                execute(machine.onEvent(input.event))
                if (input.event == BleEvent.Disconnected) trace.closed()?.let { env.log.event(it, Severity.INFO) }
            }
            is StreamInput.Refreshed -> refreshed(input)
            StreamInput.Tick -> timers.takeOverdue().forEach { execute(machine.onEvent(BleEvent.TimerFired(it))) }
        }
    }

    private fun refreshed(input: StreamInput.Refreshed) {
        val buffers = input.buffers
        if (buffers != null) {
            transport = transport.withUnlock(UnlockWindow(input.baseIndex, buffers))
            save()
        }
        execute(machine.onEvent(BleEvent.UnlockRefreshed(transport.unlockLimit)))
    }

    private fun execute(commands: List<BleCommand>) {
        for (command in commands) {
            if (command == BleCommand.ConnectDirect || command == BleCommand.ConnectAutoConnect) {
                link.armLogin(transport.loginFor(machine.nextLoginIndex))
            }
            if (!link.run(command)) executeLocal(command)
        }
    }

    private fun executeLocal(command: BleCommand) {
        when (command) {
            is BleCommand.WriteLogin -> writeLogin(command.connectionIndex)
            is BleCommand.ScheduleTimer -> timers.schedule(command.timer, command.delayMs)
            is BleCommand.CancelTimer -> timers.cancel(command.timer)
            BleCommand.RequestUnlockRefresh -> requestRefresh(machine.nextConnectionIndex)
            BleCommand.AcquireWakeLock -> wakeLock.acquire()
            BleCommand.ReleaseWakeLock -> wakeLock.release()
            is BleCommand.DeliverPacket -> {
                trace.packetDelivered()
                decoder.offer(command.packet, env.clock.nowUtcEpochMs())
            }
            is BleCommand.PersistConnectionIndex -> persistIndex(command.connectionIndex)
            is BleCommand.PublishStatus ->
                parts.sink.accept(
                    DirectCgmEvent.LinkState(transport.serial, command.status, command.lastPacketTimeUtcMs),
                )
            else -> Unit
        }
    }

    private fun writeLogin(index: Int) {
        val buffer = transport.loginFor(index)
        if (buffer == null) {
            trace.noLogin(index, transport.unlock)
            inbox.trySend(StreamInput.Radio(BleEvent.LoginWritten(false)))
        } else {
            link.writeLogin(buffer)
        }
    }

    private fun persistIndex(index: Int) {
        transport = transport.withIndex(index)
        save()
    }

    private fun save() {
        try {
            parts.store.save(transport)
        } catch (e: IOException) {
            env.log.event(CODE_STORE_FAILED, error = e)
        }
    }

    private fun requestRefresh(index: Int) {
        val request = CredentialsRequest(transport.serial, transport.tagId, PatchInfo(transport.patchInfo), index)
        scope.launch {
            val outcome = runInterruptible(env.workDispatcher) { parts.bridge.requestCredentials(request) }
            if (outcome is Oop2Outcome.Ok) {
                inbox.send(StreamInput.Refreshed(index, outcome.value.loginBuffers))
            } else {
                env.log.event(CODE_REFRESH_FAILED)
                delay(REFRESH_RETRY_MS)
                inbox.send(StreamInput.Refreshed(index, null))
            }
        }
    }
}
