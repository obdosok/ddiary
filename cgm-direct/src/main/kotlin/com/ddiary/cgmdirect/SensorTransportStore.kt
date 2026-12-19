package com.ddiary.cgmdirect

import java.io.IOException

/** Private storage of [SensorTransport]; the Android implementation lives in `noBackupFilesDir`. */
interface SensorTransportStore {
    /** Null when nothing is stored; a corrupt file throws, so a failure is never read as "empty". */
    @Throws(IOException::class)
    fun load(): SensorTransport?

    @Throws(IOException::class)
    fun save(transport: SensorTransport)

    @Throws(IOException::class)
    fun clear()
}
