package com.ddiary.cgmdirect

/**
 * The radio side of one Libre 2 link, executing [BleCommand]s one by one. It takes no decisions:
 * results come back as [BleEvent]s through the callback it was created with.
 */
interface GattLink {
    /** Opens a GATT client to the sensor; [autoConnect] waits passively until the sensor advertises. */
    fun connect(autoConnect: Boolean)

    /**
     * Holds the login for the next connection so the link writes it the moment services are found:
     * the sensor drops a link without a login within tens of milliseconds (spec 0008 item 14, D236).
     */
    fun armLogin(buffer: ByteArray?) = Unit

    /** Writes the login unless the armed one already went out in the discovery callback. */
    fun writeLogin(buffer: ByteArray)

    fun enableNotifications()

    fun disconnect()

    /** Releases the GATT client; safe to call when none exists. */
    fun close()
}
