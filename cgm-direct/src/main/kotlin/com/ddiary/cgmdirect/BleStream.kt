package com.ddiary.cgmdirect

import com.ddiary.common.Clock

/** Login, notification and packet handling of [BleSessionMachine] (spec 0008 items 14, 15, 18). */
internal class BleStream(
    private val state: BleSessionState,
    private val clock: Clock,
    private val assembler: PacketAssembler,
    private val connection: BleConnection,
) {
    fun onServicesDiscovered(out: MutableList<BleCommand>) {
        if (state.phase != BlePhase.Connected) return
        state.phase = BlePhase.LoggingIn
        state.loginSent = true
        out += BleCommand.WriteLogin(state.loginIndex)
    }

    fun onLoginWritten(success: Boolean, out: MutableList<BleCommand>) {
        if (state.phase != BlePhase.LoggingIn) return
        if (success) {
            state.phase = BlePhase.EnablingNotifications
            out += BleCommand.EnableNotifications
        } else {
            connection.startDisconnect(out)
        }
    }

    fun onNotificationsEnabled(success: Boolean, out: MutableList<BleCommand>) {
        if (state.phase != BlePhase.EnablingNotifications) return
        if (success) state.phase = BlePhase.Streaming else connection.startDisconnect(out)
    }

    fun onFragment(bytes: ByteArray, out: MutableList<BleCommand>) {
        if (state.phase != BlePhase.Streaming && state.phase != BlePhase.EnablingNotifications) return
        when (val outcome = assembler.offer(bytes)) {
            is AssemblyOutcome.Complete -> onPacket(outcome.packet, out)
            AssemblyOutcome.Duplicate -> state.lastActivityMs = clock.nowUtcEpochMs()
            AssemblyOutcome.Partial, is AssemblyOutcome.Rejected -> Unit
        }
    }

    private fun onPacket(packet: ByteArray, out: MutableList<BleCommand>) {
        val now = clock.nowUtcEpochMs()
        state.lastActivityMs = now
        state.lastPacketMs = now
        state.phase = BlePhase.Streaming
        if (state.packetsInSession == 0) {
            state.releaseWakeLock(out)
            state.connectionIndex = state.loginIndex + 1
            state.probeStep = 0
            out += BleCommand.PersistConnectionIndex(state.connectionIndex)
            state.requestRefreshIfShort(out)
        }
        state.packetsInSession++
        out += BleCommand.DeliverPacket(packet)
        state.setStatus(LinkStatus.Streaming, out, force = true)
    }
}
