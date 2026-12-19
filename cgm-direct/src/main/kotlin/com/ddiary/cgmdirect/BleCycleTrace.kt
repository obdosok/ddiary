package com.ddiary.cgmdirect

/**
 * How far one BLE connection got before it closed without a packet, as a content-free event code
 * (step name and fragment count only; spec 0008 Constraints, D235).
 */
internal class BleCycleTrace {
    private var step: String? = null
    private var fragments = 0
    private var packets = 0

    fun observe(event: BleEvent) {
        when (event) {
            BleEvent.Connected -> reset("connected")
            BleEvent.ServicesDiscovered -> step = "services"
            is BleEvent.LoginWritten -> step = if (event.success) "login_ok" else "login_failed"
            is BleEvent.NotificationsEnabled -> step = if (event.success) "notify_ok" else "notify_failed"
            is BleEvent.FragmentReceived -> fragments++
            else -> Unit
        }
    }

    fun packetDelivered() {
        packets++
    }

    fun noLogin(index: Int, window: UnlockWindow) {
        step = when {
            window.buffers.isEmpty() -> "no_login_empty_window"
            index < window.baseIndex -> "no_login_before_window"
            else -> "no_login_after_window"
        }
    }

    /** The code to log when the connection that just closed delivered no packet, else null. */
    fun closed(): String? {
        val reached = step ?: return null
        val code = if (packets == 0) "$CODE_PREFIX$reached.f${minOf(fragments, MAX_FRAGMENTS)}" else null
        step = null
        return code
    }

    private fun reset(first: String) {
        step = first
        fragments = 0
        packets = 0
    }

    private companion object {
        const val CODE_PREFIX = "cgm_direct.ble_unproductive."
        const val MAX_FRAGMENTS = 9
    }
}
