package com.ddiary.platform.nfcpen.wire

/** READ BINARY / UPDATE BINARY plans for the NDEF file, split by the capability container limits (spec 0005 5.1). */
object NdefFileCommands {
    const val NLEN_SIZE = 2
    private const val APDU_DATA_MAX = 0xFF
    private const val OFFSET_MAX = 0xFFFF
    private const val BYTE_BITS = 8
    private const val BYTE_MASK = 0xFF

    /** READ BINARY for `NLEN` at offset 0; the transport retries a non-success status up to 3 times. */
    fun readNlenCommand(): ByteArray = Type4Commands.readBinary(0, NLEN_SIZE)

    /** Returns `NLEN` from a 2-byte READ BINARY body, or null when the body has another size. */
    fun parseNlen(body: ByteArray): Int? {
        if (body.size != NLEN_SIZE) return null
        val high = (body[0].toInt() and BYTE_MASK) shl BYTE_BITS
        val low = body[1].toInt() and BYTE_MASK
        return high or low
    }

    /** READ BINARY commands for `NLEN` bytes from offset 2, chunked by `min(255, MLe)`. */
    fun readMessage(nlen: Int, mle: Int): List<ByteArray> {
        require(nlen in 0..OFFSET_MAX) { "NLEN does not fit u16" }
        require(mle >= 1) { "MLe must be positive" }
        require(NLEN_SIZE + nlen <= OFFSET_MAX + 1) { "NDEF message exceeds the file offset range" }
        if (nlen == 0) return emptyList()
        val chunk = minOf(APDU_DATA_MAX, mle)
        val commands = mutableListOf<ByteArray>()
        var offset = NLEN_SIZE
        var remaining = nlen
        while (remaining > 0) {
            val length = minOf(chunk, remaining)
            commands += Type4Commands.readBinary(offset, length)
            offset += length
            remaining -= length
        }
        return commands
    }

    /**
     * UPDATE BINARY commands for a manager message `M`: one command when `2 + |M|` fits in `min(255, MLc)`,
     * otherwise `NLEN = 0` with the first chunk, following chunks at `2 + written`, and a final `NLEN = |M|`.
     */
    fun writeMessage(message: ByteArray, mlc: Int): List<ByteArray> {
        require(message.size in 0..OFFSET_MAX) { "NLEN does not fit u16" }
        require(NLEN_SIZE + message.size <= OFFSET_MAX + 1) { "NDEF message exceeds the file offset range" }
        val maxData = minOf(APDU_DATA_MAX, mlc)
        require(maxData >= NLEN_SIZE) { "MLc too small for NLEN" }
        val nlen = byteArrayOf((message.size ushr BYTE_BITS).toByte(), message.size.toByte())
        if (NLEN_SIZE + message.size <= maxData) {
            return listOf(Type4Commands.updateBinary(0, nlen + message))
        }
        require(maxData > NLEN_SIZE) { "MLc too small for the first chunk" }
        val commands = mutableListOf<ByteArray>()
        var written = 0
        val firstLength = minOf(message.size, maxData - NLEN_SIZE)
        val firstData = byteArrayOf(0, 0) + message.copyOfRange(0, firstLength)
        commands += Type4Commands.updateBinary(0, firstData)
        written += firstLength
        while (written < message.size) {
            val length = minOf(maxData, message.size - written)
            commands += Type4Commands.updateBinary(NLEN_SIZE + written, message.copyOfRange(written, written + length))
            written += length
        }
        commands += Type4Commands.updateBinary(0, nlen)
        return commands
    }
}
