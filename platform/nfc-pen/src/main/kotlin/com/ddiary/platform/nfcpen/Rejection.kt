package com.ddiary.platform.nfcpen

/** Ends a session as a typed failure from inside a decoder; converted to a [PenReadResult] at the boundary. */
internal class Rejection(
    val result: PenReadResult.Failure,
    /** A finer, content-free log code than the result's own, e.g. which framing rule a record broke. */
    val code: String? = null,
) : RuntimeException(result.toString())

internal fun malformed(): Nothing = throw Rejection(PenReadResult.Malformed)

/** Malformed with a content-free log code naming what arrived instead (D232). */
internal fun malformed(code: String): Nothing = throw Rejection(PenReadResult.Malformed, code)

internal fun unsupported(): Nothing = throw Rejection(PenReadResult.Unsupported)

internal fun notAPen(): Nothing = throw Rejection(PenReadResult.NotAPen)
