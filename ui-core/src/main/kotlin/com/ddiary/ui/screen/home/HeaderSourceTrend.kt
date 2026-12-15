package com.ddiary.ui.screen.home

/**
 * Source-provided arrow and delta; never computed in Level A (UI spec 0006 section 2). The domain
 * model carries no trend field yet, so the header receives it as an optional parameter.
 */
data class HeaderSourceTrend(
    val arrowText: String,
    val deltaText: String,
)
