package com.ddiary.cgmdirect

/** Mutable state shared by the handlers of [BleSessionMachine], with the helpers every handler needs. */
internal class BleSessionState {
    var phase = BlePhase.Idle
    var status: LinkStatus? = null
    var connectionIndex = 0
    var unlockLimit = 0
    var refreshPending = false
    var backoffStep = 0
    var attemptStartMs = 0L
    var autoWaitStartMs = 0L
    var lastActivityMs = 0L
    var lastPacketMs: Long? = null
    var packetsInSession = 0
    var wakeLockHeld = false

    fun setStatus(newStatus: LinkStatus, out: MutableList<BleCommand>, force: Boolean = false) {
        if (!force && status == newStatus) return
        status = newStatus
        out += BleCommand.PublishStatus(newStatus, lastPacketMs)
    }

    fun acquireWakeLock(out: MutableList<BleCommand>) {
        if (wakeLockHeld) return
        wakeLockHeld = true
        out += BleCommand.AcquireWakeLock
        out += BleCommand.ScheduleTimer(BleTimer.WakeLock, BleSessionMachine.WAKE_LOCK_MAX_MS)
    }

    fun releaseWakeLock(out: MutableList<BleCommand>) {
        if (!wakeLockHeld) return
        wakeLockHeld = false
        out += BleCommand.ReleaseWakeLock
        out += BleCommand.CancelTimer(BleTimer.WakeLock)
    }

    fun requestRefreshIfShort(out: MutableList<BleCommand>) {
        if (refreshPending || unlockLimit - connectionIndex > BleSessionMachine.UNLOCK_REFRESH_MARGIN) return
        refreshPending = true
        out += BleCommand.RequestUnlockRefresh
    }
}
