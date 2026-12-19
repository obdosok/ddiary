package com.ddiary.cgmdirect

import com.ddiary.common.Clock

/** Joins the 20, 18 and 8 byte fragments of one 46-byte sensor packet (spec 0008 item 15). */
class PacketAssembler(private val clock: Clock) {
    private val buffer = ByteArray(PACKET_SIZE)
    private var filled = 0
    private var lastFragmentMs = 0L
    private var previous: ByteArray? = null

    fun offer(fragment: ByteArray): AssemblyOutcome {
        val now = clock.nowUtcEpochMs()
        if (filled > 0 && now - lastFragmentMs > GAP_RESET_MS) filled = 0
        val outcome = when {
            fragment.size !in FRAGMENT_SIZES -> reject(FragmentFault.WrongSize)
            fragment.size != FRAGMENT_SIZES[nextIndex()] -> restartOrReject(fragment, now)
            else -> {
                store(fragment, now)
                if (filled == PACKET_SIZE) finish() else AssemblyOutcome.Partial
            }
        }
        return outcome
    }

    fun reset() {
        filled = 0
    }

    private fun reject(fault: FragmentFault): AssemblyOutcome {
        filled = 0
        return AssemblyOutcome.Rejected(fault)
    }

    private fun restartOrReject(fragment: ByteArray, now: Long): AssemblyOutcome {
        filled = 0
        if (fragment.size == FRAGMENT_SIZES[0]) store(fragment, now)
        return AssemblyOutcome.Rejected(FragmentFault.OutOfOrder)
    }

    private fun nextIndex(): Int = when (filled) {
        0 -> 0
        FRAGMENT_SIZES[0] -> 1
        else -> 2
    }

    private fun store(fragment: ByteArray, now: Long) {
        fragment.copyInto(buffer, filled)
        filled += fragment.size
        lastFragmentMs = now
    }

    private fun finish(): AssemblyOutcome {
        filled = 0
        val packet = buffer.copyOf()
        if (previous?.contentEquals(packet) == true) return AssemblyOutcome.Duplicate
        previous = packet
        return AssemblyOutcome.Complete(packet.copyOf())
    }

    companion object {
        const val PACKET_SIZE = 46
        const val GAP_RESET_MS = 3_000L
        private val FRAGMENT_SIZES = intArrayOf(20, 18, 8)
    }
}
