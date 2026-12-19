package com.ddiary.platform.watch

/** A named, coloured graph line (`color` like "0xBBBBBB") or target guide of the watch face. */
data class WatchLine(val name: String, val color: String, val points: List<WatchPoint>)
