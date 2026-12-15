package com.ddiary.ui.screen.home

/** Header states by reading age: fresh up to 15 min, stale up to 1 h, no data beyond (UI spec 0006). */
enum class HomeHeaderFreshness {
    FRESH,
    STALE,
    NO_DATA,
}
