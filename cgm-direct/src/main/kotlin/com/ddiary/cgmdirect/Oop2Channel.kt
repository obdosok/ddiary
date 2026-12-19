package com.ddiary.cgmdirect

/** Broadcast transport to OOP2, fakeable in tests; the Android implementation is [AndroidOop2Channel]. */
interface Oop2Channel {
    /**
     * Registers a receiver for [action] and returns the handle that unregisters it. [onJson] gets the
     * `json` extra of each broadcast, or null when it is missing, on an arbitrary thread.
     */
    fun listen(action: String, onJson: (String?) -> Unit): AutoCloseable

    /** Sends an explicit broadcast to the OOP2 package only; extras are `String`, `Int`, `Long` or `ByteArray`. */
    fun send(action: String, extras: Map<String, Any>)
}
