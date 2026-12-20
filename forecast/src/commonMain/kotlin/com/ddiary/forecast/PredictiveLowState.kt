package com.ddiary.forecast

/** Carried by the caller between evaluations; the evaluator stores nothing itself. */
data class PredictiveLowState(val lastHitMs: Long? = null, val mutedUntilMs: Long? = null) {
    companion object {
        val INITIAL = PredictiveLowState()
    }
}
