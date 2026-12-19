package com.ddiary.cgmdirect

/**
 * The radio side of one Libre 2 link, executing [BleCommand]s one by one. It takes no decisions:
 * results come back as [BleEvent]s through the callback it was created with.
 */
interface GattLink {
    /** Opens a GATT client to the sensor; [autoConnect] waits passively until the sensor advertises. */
    fun connect(autoConnect: Boolean)

    fun writeLogin(buffer: ByteArray)

    fun enableNotifications()

    fun disconnect()

    /** Releases the GATT client; safe to call when none exists. */
    fun close()
}
