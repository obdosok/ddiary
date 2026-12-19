package com.ddiary.cgmdirect

/** Parsed BLE decode reply: one minute value and its sensor minute, each absent when OOP2 did not send it. */
internal class Oop2BleReply(val rowId: Int, val glucose: Double?, val sensorMinute: Int?) {
    override fun toString(): String = "Oop2BleReply(redacted)"
}
