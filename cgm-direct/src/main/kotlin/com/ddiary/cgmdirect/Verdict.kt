package com.ddiary.cgmdirect

/** Result of checking one reply against its request. */
internal sealed interface Verdict<out T> {
    data class Accepted<T>(val value: T) : Verdict<T>

    /** OOP2 answered this request but could not decode it (no decoded buffer). */
    data object Declined : Verdict<Nothing>

    data class Rejected(val reason: ReplyRejection) : Verdict<Nothing>
}
