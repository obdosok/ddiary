package com.ddiary.cgmdirect

import com.ddiary.common.Clock

/** Timer handling of [BleSessionMachine]: watchdog, backoff, force close and wake lock (spec 0008 items 16-17). */
internal class BleTimers(
    private val state: BleSessionState,
    private val clock: Clock,
    private val connection: BleConnection,
) {
    fun onTimer(timer: BleTimer, out: MutableList<BleCommand>) {
        when (timer) {
            BleTimer.Watchdog -> if (state.phase != BlePhase.Idle) watchdog(out)
            BleTimer.Backoff -> if (state.phase == BlePhase.BackingOff) connection.beginConnect(out)
            BleTimer.ForceClose -> if (state.phase == BlePhase.Disconnecting) connection.drop(out)
            BleTimer.WakeLock -> state.releaseWakeLock(out)
        }
    }

    private fun watchdog(out: MutableList<BleCommand>) {
        out += BleCommand.ScheduleTimer(BleTimer.Watchdog, BleSessionMachine.WATCHDOG_INTERVAL_MS)
        val now = clock.nowUtcEpochMs()
        when (state.phase) {
            BlePhase.ConnectingDirect ->
                if (now - state.attemptStartMs >= BleSessionMachine.NO_PACKET_CONNECT_LIMIT_MS) fallBack(out)
            BlePhase.WaitingAuto ->
                if (now - state.autoWaitStartMs >= BleSessionMachine.AUTO_CONNECT_RECYCLE_MS) recycle(out)
            BlePhase.Connected, BlePhase.LoggingIn, BlePhase.EnablingNotifications, BlePhase.Streaming ->
                if (isSilent(now)) connection.startDisconnect(out)
            BlePhase.Idle, BlePhase.AwaitingUnlock, BlePhase.BackingOff, BlePhase.Disconnecting -> Unit
        }
    }

    private fun isSilent(now: Long): Boolean = if (state.packetsInSession == 0) {
        now - state.attemptStartMs >= BleSessionMachine.NO_PACKET_CONNECT_LIMIT_MS
    } else {
        now - state.lastActivityMs >= BleSessionMachine.LIVE_SILENCE_LIMIT_MS
    }

    private fun fallBack(out: MutableList<BleCommand>) {
        out += BleCommand.Close
        state.releaseWakeLock(out)
        connection.waitWithAutoConnect(out)
    }

    private fun recycle(out: MutableList<BleCommand>) {
        out += BleCommand.Close
        connection.waitWithAutoConnect(out)
    }
}
