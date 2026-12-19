package com.ddiary.ui.full.home

/** A named graph line (`color` like `0xFFFF00`) with `[utc ms, value in the display unit]` points. */
data class WatchGraphLine(val name: String, val color: String, val points: List<Pair<Long, Double>>)
