package com.ddiary.cgmdirect

import com.ddiary.common.Clock

/** Connection lifecycle of [BleSessionMachine]: start, stop, connect attempts, drops and backoff. */
internal class BleConnection(
    private val state: BleSessionState,
    private val clock: Clock,
    private val assembler: PacketAssembler,
) {
    fun start(event: BleEvent.Start, out: MutableList<BleCommand>) {
        if (state.phase != BlePhase.Idle) return
        state.connectionIndex = event.connectionIndex
        state.unlockLimit = event.unlockLimit
        state.refreshPending = false
        state.backoffStep = 0
        state.lastPacketMs = null
        out += BleCommand.ScheduleTimer(BleTimer.Watchdog, BleSessionMachine.WATCHDOG_INTERVAL_MS)
        beginConnect(out)
    }

    fun stop(out: MutableList<BleCommand>) {
        if (state.phase == BlePhase.Idle) return
        BleTimer.entries.forEach { out += BleCommand.CancelTimer(it) }
        state.releaseWakeLock(out)
        if (state.phase.isLinkPhase) out += BleCommand.Close
        assembler.reset()
        state.phase = BlePhase.Idle
        state.status = null
    }

    fun beginConnect(out: MutableList<BleCommand>) {
        state.requestRefreshIfShort(out)
        if (state.connectionIndex >= state.unlockLimit) {
            state.phase = BlePhase.AwaitingUnlock
            state.setStatus(LinkStatus.Waiting, out)
            return
        }
        newSession()
        state.phase = BlePhase.ConnectingDirect
        state.acquireWakeLock(out)
        out += BleCommand.ConnectDirect
        state.setStatus(LinkStatus.Connecting, out)
    }

    fun onConnected(out: MutableList<BleCommand>) {
        val phase = state.phase
        if (phase != BlePhase.ConnectingDirect && phase != BlePhase.WaitingAuto) return
        if (phase == BlePhase.WaitingAuto) {
            newSession()
            state.acquireWakeLock(out)
            state.setStatus(LinkStatus.Connecting, out)
        }
        state.phase = BlePhase.Connected
    }

    fun waitWithAutoConnect(out: MutableList<BleCommand>) {
        state.phase = BlePhase.WaitingAuto
        state.autoWaitStartMs = clock.nowUtcEpochMs()
        out += BleCommand.ConnectAutoConnect
        state.setStatus(LinkStatus.Waiting, out)
    }

    fun startDisconnect(out: MutableList<BleCommand>) {
        state.phase = BlePhase.Disconnecting
        out += BleCommand.Disconnect
        out += BleCommand.ScheduleTimer(BleTimer.ForceClose, BleSessionMachine.FORCE_CLOSE_MS)
    }

    fun drop(out: MutableList<BleCommand>) {
        out += BleCommand.CancelTimer(BleTimer.ForceClose)
        state.releaseWakeLock(out)
        out += BleCommand.Close
        val productive = state.packetsInSession > 0
        // A refused login means the sensor is there; the probe wants the next index soon (D236).
        val refused = !productive && state.loginSent
        if (refused) state.advanceProbe()
        if (productive || refused) state.backoffStep = 0
        val ladder = BleSessionMachine.BACKOFF_MS
        val delay = ladder[minOf(state.backoffStep, ladder.lastIndex)]
        state.backoffStep++
        state.phase = BlePhase.BackingOff
        out += BleCommand.ScheduleTimer(BleTimer.Backoff, delay)
        state.setStatus(if (productive) LinkStatus.Lost else LinkStatus.Waiting, out)
    }

    fun onUnlockRefreshed(newLimit: Int, out: MutableList<BleCommand>) {
        state.unlockLimit = newLimit
        state.refreshPending = false
        if (state.phase == BlePhase.AwaitingUnlock) beginConnect(out)
    }

    private fun newSession() {
        state.attemptStartMs = clock.nowUtcEpochMs()
        state.lastActivityMs = state.attemptStartMs
        state.packetsInSession = 0
        state.loginSent = false
        assembler.reset()
    }
}
