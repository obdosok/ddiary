package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.wire.PenDoseEntry

/**
 * Measures in which order a pen sends its entries and segments and how long the read takes (T06.22); remove it with
 * its two call sites once a later task has decided what to do with the order. The code names no dose, no dose time and
 * no serial.
 */
internal class ReadOrderProbe(private val now: () -> Long) {
    private val startedAt = now()
    private var transferStartedAt: Long? = null
    private val entryOrder = Direction()
    private val segmentOrder = Direction()
    private var previousEntry: Long? = null
    private var previousSegmentFirst: Long? = null
    private var segmentHasEntries = false
    private var segments = 0
    private var reports = 0

    fun segmentStarted() {
        if (transferStartedAt == null) transferStartedAt = now()
        segments++
        previousEntry = null
        segmentHasEntries = false
    }

    /** Compares the pen-clock times of consecutive raw entries; entries that do not decode are skipped. */
    fun report(entries: List<ByteArray>) {
        reports++
        for (entry in entries) {
            val time = (PenDoseEntry.parse(entry) as? PenDoseEntry.Decoded)?.relativeSeconds ?: continue
            previousEntry?.let { entryOrder.add(it, time) }
            previousEntry = time
            if (!segmentHasEntries) {
                segmentHasEntries = true
                previousSegmentFirst?.let { segmentOrder.add(it, time) }
                previousSegmentFirst = time
            }
        }
    }

    fun code(): String {
        val end = now()
        val transferStart = transferStartedAt ?: end
        return "nfcpen.read_order.entries_${entryOrder.label()}.segment_order_${segmentLabel()}" +
            ".segment_count_$segments.report_count_$reports" +
            ".handshake_ms${transferStart - startedAt}.transfer_ms${end - transferStart}"
    }

    private fun segmentLabel(): String = when {
        segments == 0 -> "none"
        segments == 1 -> "single"
        else -> segmentOrder.label()
    }

    private class Direction {
        private var ascending = false
        private var descending = false

        fun add(previous: Long, current: Long) {
            if (current > previous) ascending = true
            if (current < previous) descending = true
        }

        fun label(): String = when {
            ascending && descending -> "mixed"
            ascending -> "oldest_first"
            descending -> "newest_first"
            else -> "unknown"
        }
    }
}
