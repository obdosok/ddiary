package com.ddiary.cgmdirect

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

private const val FORMAT_VERSION = 3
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
            val tagId = input.readBytes(input.readInt())
            val patchInfo = input.readBytes(input.readInt())
            val mac = input.readBytes(MAC_SIZE)
            val index = input.readInt()
            val base = input.readInt()
            val count = input.readInt()
            if (count !in 0..MAX_BUFFERS) throw IOException("bad buffer count")
            val buffers = List(count) { input.readBytes(input.readInt()) }
            val anchor = if (input.readBoolean()) LastScan(input.readInt(), input.readLong()) else null
            return SensorTransport(serial, tagId, patchInfo, mac, index, UnlockWindow(base, buffers)).withAnchor(anchor)
        }
    }

    @Throws(IOException::class)
    override fun save(transport: SensorTransport) {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.writeInt(FORMAT_VERSION)
            data.writeUTF(transport.serial.value)
            data.writeInt(transport.tagId.size)
            data.write(transport.tagId)
            data.writeInt(transport.patchInfo.size)
            data.write(transport.patchInfo)
            data.write(transport.mac)
            data.writeInt(transport.connectionIndex)
            data.writeInt(transport.unlock.baseIndex)
            data.writeInt(transport.unlock.buffers.size)
            transport.unlock.buffers.forEach { data.writeInt(it.size); data.write(it) }
            data.writeBoolean(transport.anchor != null)
            transport.anchor?.let { data.writeInt(it.ageMinutes); data.writeLong(it.captureTimeUtcMs) }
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
