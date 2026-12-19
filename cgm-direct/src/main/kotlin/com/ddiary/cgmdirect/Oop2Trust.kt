package com.ddiary.cgmdirect

/** Check of the OOP2 signing certificate against the pinned digest (ADR 0011 Section 4); digests are hex SHA-256. */
sealed interface Oop2Trust {
    data object Trusted : Oop2Trust

    data object NotInstalled : Oop2Trust

    /** The pin could not be read or written; nothing is decoded until storage works. */
    data object StorageFailed : Oop2Trust

    /** Decoding stays stopped until the user calls [Oop2Pin.trustCurrent]; the setup screen shows both digests. */
    data class SignatureChanged(val pinned: String, val current: String) : Oop2Trust
}
