package com.ddiary.diary

/** Free-text onset, peak, and duration as the user typed them; `null` when left blank (UI spec 0005). */
data class CustomInsulinTimings(
    val onset: String? = null,
    val peak: String? = null,
    val duration: String? = null,
)
