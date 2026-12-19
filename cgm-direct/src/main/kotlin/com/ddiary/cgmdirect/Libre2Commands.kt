package com.ddiary.cgmdirect

private const val FLAGS = 0x02
private const val PATCH_INFO_COMMAND = 0xA1
private const val READ_MULTIPLE_COMMAND = 0x23
private const val MANUFACTURER_BYTE = 6
private const val STATUS_OK = 0
private const val BLOCK_SIZE = 8
private const val MAC_SIZE = 6
private const val PATCH_INFO_SIZE = 6

/** ISO 15693 command frames and reply checks of spec 0008 items 1, 2 and 4. */
internal object Libre2Commands {
    const val FRAM_BLOCKS = 43
    const val BLOCKS_PER_READ = 3

    fun patchInfo(tagId: ByteArray): ByteArray =
        byteArrayOf(FLAGS.toByte(), PATCH_INFO_COMMAND.toByte(), tagId[MANUFACTURER_BYTE])

    fun readBlocks(first: Int, count: Int): ByteArray =
        byteArrayOf(FLAGS.toByte(), READ_MULTIPLE_COMMAND.toByte(), first.toByte(), (count - 1).toByte())

    fun enableStreaming(tagId: ByteArray, unlock: ByteArray): ByteArray = patchInfo(tagId) + unlock

    fun parsePatchInfo(reply: ByteArray): PatchInfo? =
        if (reply.size == 1 + PATCH_INFO_SIZE && reply[0].toUnsigned() == STATUS_OK) {
            PatchInfo(reply.copyOfRange(1, reply.size))
        } else {
            null
        }

    fun parseBlocks(reply: ByteArray, count: Int): ByteArray? =
        if (reply.size == 1 + count * BLOCK_SIZE && reply[0].toUnsigned() == STATUS_OK) {
            reply.copyOfRange(1, reply.size)
        } else {
            null
        }

    /** The sensor's BLE MAC in normal order; the reply carries it reversed. */
    fun parseMac(reply: ByteArray): ByteArray? =
        if (reply.size == 1 + MAC_SIZE && reply[0].toUnsigned() == STATUS_OK) {
            reply.copyOfRange(1, reply.size).reversedArray()
        } else {
            null
        }
}
