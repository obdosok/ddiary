package com.ddiary.cgmdirect

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

private const val FORMAT_VERSION = 1
private const val MAX_BUFFERS = 4096
private const val MAX_BUFFER_SIZE = 4096

/** [SensorTransportStore] in one file of [directory]; pass the app's `noBackupFilesDir`. */
class FileSensorTransportStore(directory: File) : SensorTransportStore {
    private val file = File(directory, "libre2-transport.bin")

    @Throws(IOException::class)
    override fun load(): SensorTransport? {
        if (!file.exists()) return null
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != FORMAT_VERSION) throw IOException("unknown transport format")
            val serial = SensorSerial(input.readUTF())
            val mac = input.readBytes(MAC_SIZE)
            val index = input.readInt()
            val count = input.readInt()
            if (count !in 0..MAX_BUFFERS) throw IOException("bad buffer count")
            return SensorTransport(serial, mac, index, List(count) { input.readBytes(input.readInt()) })
        }
    }

    @Throws(IOException::class)
    override fun save(transport: SensorTransport) {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.writeInt(FORMAT_VERSION)
            data.writeUTF(transport.serial.value)
            data.write(transport.mac)
            data.writeInt(transport.connectionIndex)
            data.writeInt(transport.unlockBuffers.size)
            transport.unlockBuffers.forEach { data.writeInt(it.size); data.write(it) }
        }
        writeAtomically(file, out.toByteArray())
    }

    @Throws(IOException::class)
    override fun clear() {
        if (file.exists() && !file.delete()) throw IOException("cannot delete transport file")
    }

    private fun DataInputStream.readBytes(size: Int): ByteArray {
        if (size !in 0..MAX_BUFFER_SIZE) throw IOException("bad buffer size")
        return ByteArray(size).also { readFully(it) }
    }

    private companion object {
        const val MAC_SIZE = 6
    }
}
