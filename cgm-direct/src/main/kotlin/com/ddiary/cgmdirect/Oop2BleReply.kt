package com.ddiary.cgmdirect

/**
 * Parsed BLE decode reply (spec 0008 item 11): the echoed time when OOP2 sent it and the current
 * minute's value, element 0 of `TrendBg`, absent when OOP2 sent no trend.
 */
internal class Oop2BleReply(val rowId: Int, val timestampUtcMs: Long?, val currentMgDl: Double?) {
    override fun toString(): String = "Oop2BleReply(redacted)"
}
