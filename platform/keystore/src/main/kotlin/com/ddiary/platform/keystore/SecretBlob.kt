package com.ddiary.platform.keystore

/** On-disk layout: version byte, IV length byte, IV, ciphertext (including the GCM tag). */
internal object SecretBlob {
    private const val VERSION: Byte = 1
    private const val HEADER_SIZE = 2
    private const val BYTE_MASK = 0xFF

    fun encode(cipherText: CipherText): ByteArray =
        byteArrayOf(VERSION, cipherText.iv.size.toByte()) + cipherText.iv + cipherText.bytes

    /** Returns `null` for any layout this version does not understand. */
    fun decode(blob: ByteArray): CipherText? {
        val ivSize = if (blob.size >= HEADER_SIZE) blob[1].toInt() and BYTE_MASK else 0
        val valid = blob.size > HEADER_SIZE + ivSize && blob[0] == VERSION && ivSize > 0
        return if (valid) {
            CipherText(
                iv = blob.copyOfRange(HEADER_SIZE, HEADER_SIZE + ivSize),
                bytes = blob.copyOfRange(HEADER_SIZE + ivSize, blob.size),
            )
        } else {
            null
        }
    }
}
