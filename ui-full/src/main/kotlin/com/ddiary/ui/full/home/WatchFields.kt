package com.ddiary.ui.full.home

/** Level B `bg` fields of the watch feed, ready to serve (spec 8.2); empty strings mean "none". */
data class WatchFields(
    val delta: String = "",
    val trend: String = NO_TREND,
    val isHigh: Boolean = false,
    val isLow: Boolean = false,
    val tir: String = "",
    val tirLow: String = "",
    val tirHigh: String = "",
)
