package com.ddiary.diary

/**
 * Totals of one routed page: applied and ignored writes, skipped events (invalid, future,
 * unresolvable, and unknown source event types), and insulin written with the default product
 * (docs/specs/0004-diary.md).
 */
data class RouteResult(
    val written: Int,
    val ignored: Int,
    val skipped: Int,
    val unmatchedProduct: Int,
)
