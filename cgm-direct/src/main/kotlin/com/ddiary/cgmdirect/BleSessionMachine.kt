package com.ddiary.cgmdirect

import com.ddiary.common.Clock

/**
 * Event-in, commands-out state machine of one Libre 2 BLE link (spec 0008 items 13-18, ADR 0011 Section 5).
 * It never decrypts and never touches GATT; time comes from the injected [clock].
 */
class BleSessionMachine(clock: Clock, assembler: PacketAssembler) {
    private val state = BleSessionState()
    private val connection = BleConnection(state, clock, assembler)
    private val stream = BleStream(state, clock, assembler, connection)
    private val timers = BleTimers(state, clock, connection)

    /** The connection index the next login will use. */
    val nextConnectionIndex: Int get() = state.connectionIndex

    val nextLoginIndex: Int get() = state.loginIndex

    fun onEvent(event: BleEvent): List<BleCommand> {
        val out = mutableListOf<BleCommand>()
        when (event) {
            is BleEvent.Start -> connection.start(event, out)
            BleEvent.Stop -> connection.stop(out)
            BleEvent.Connected -> connection.onConnected(out)
            BleEvent.ServicesDiscovered -> stream.onServicesDiscovered(out)
            is BleEvent.LoginWritten -> stream.onLoginWritten(event.success, out)
            is BleEvent.NotificationsEnabled -> stream.onNotificationsEnabled(event.success, out)
            is BleEvent.FragmentReceived -> stream.onFragment(event.bytes, out)
            BleEvent.Disconnected -> if (state.phase.isLinkPhase) connection.drop(out)
            is BleEvent.TimerFired -> timers.onTimer(event.timer, out)
            is BleEvent.UnlockRefreshed -> connection.onUnlockRefreshed(event.unlockLimit, out)
        }
        return out
    }

    companion object {
        val BACKOFF_MS = longArrayOf(15_000, 30_000, 60_000, 120_000, 300_000)
        const val WATCHDOG_INTERVAL_MS = 20_000L
        const val NO_PACKET_CONNECT_LIMIT_MS = 45_000L
        const val LIVE_SILENCE_LIMIT_MS = 150_000L
        const val AUTO_CONNECT_RECYCLE_MS = 600_000L
        const val FORCE_CLOSE_MS = 5_000L
        const val WAKE_LOCK_MAX_MS = 60_000L

        /** Ask OOP2 for fresh unlock buffers when this many connection indexes or fewer remain (spec 0008 item 18). */
        const val UNLOCK_REFRESH_MARGIN = 100
    }
}
