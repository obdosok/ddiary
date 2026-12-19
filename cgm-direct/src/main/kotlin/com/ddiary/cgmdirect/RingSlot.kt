package com.ddiary.cgmdirect

/** A ring record: its sensor minute and its index in OOP2's `TrendBg` / `HistoricBg` array. */
data class RingSlot(val sensorMinute: Int, val index: Int)
