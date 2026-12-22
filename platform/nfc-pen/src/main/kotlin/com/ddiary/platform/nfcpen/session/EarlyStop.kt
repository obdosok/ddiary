package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.wire.PenDoseEntry

/**
 * Spec 0005 section 5 "Early stop": whether the reports received so far already reach the newest dose the diary has.
 * It says yes only while the entries are newest first, and only after that order has shown itself: a lone entry of an
 * oldest-first pen must not end the read.
 */
internal class EarlyStop(private val knownCounter: Long?) {
    private var previous: Long? = null
    private var descended = false
    private var ascended = false
    private var reached = false

    fun afterReport(reportTimeSeconds: Long, entries: List<ByteArray>): Boolean {
        val known = knownCounter ?: return false
        for (entry in entries) {
            val time = (PenDoseEntry.parse(entry) as? PenDoseEntry.Decoded)?.relativeSeconds ?: continue
            previous?.let {
                if (time < it) descended = true
                if (time > it) ascended = true
            }
            previous = time
            if (time <= known) reached = true
        }
        // A counter later than the pen's time now means the pen's clock was reset.
        return reached && descended && !ascended && known <= reportTimeSeconds
    }
}
