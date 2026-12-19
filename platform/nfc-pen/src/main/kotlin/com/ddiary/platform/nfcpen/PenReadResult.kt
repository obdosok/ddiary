package com.ddiary.platform.nfcpen

import com.ddiary.domain.insulin.PenScan

/** Outcome of one tap session (ADR 0010 Decision 2); a failure never carries pen data. */
sealed interface PenReadResult {
    data class Read(val scan: PenScan) : PenReadResult

    sealed interface Failure : PenReadResult

    data object TagLost : Failure

    data object NotAPen : Failure

    data object Unsupported : Failure

    data object Malformed : Failure
}
