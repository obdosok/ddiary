package com.ddiary.diary

/** Outcome of [ChangePenInsulinUseCase]. */
enum class ChangePenInsulinResult {
    Changed,

    /** The insulin is not in the catalog or is hidden; nothing was written. */
    InsulinNotAvailable,
}
