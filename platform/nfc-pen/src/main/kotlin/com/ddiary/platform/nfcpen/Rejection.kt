package com.ddiary.platform.nfcpen

/** Ends a session as a typed failure from inside a decoder; converted to a [PenReadResult] at the boundary. */
internal class Rejection(val result: PenReadResult.Failure) : RuntimeException(result.toString())

internal fun malformed(): Nothing = throw Rejection(PenReadResult.Malformed)

internal fun unsupported(): Nothing = throw Rejection(PenReadResult.Unsupported)

internal fun notAPen(): Nothing = throw Rejection(PenReadResult.NotAPen)
