package com.ddiary.cgmdirect

import java.io.IOException

private const val BLOCK_SIZE = 8
private const val TAG_ID_SIZE = 8

/** Patch-info and FRAM reads over a [TagTransceiver]; null means the tag answered with something unusable. */
internal object TagIo {
    @Throws(IOException::class)
    fun patchInfo(tag: TagTransceiver): PatchInfo? =
        if (tag.tagId.size != TAG_ID_SIZE) {
            null
        } else {
            Libre2Commands.parsePatchInfo(tag.transceive(Libre2Commands.patchInfo(tag.tagId)))
        }

    @Throws(IOException::class)
    fun fram(tag: TagTransceiver): ByteArray? {
        val image = ByteArray(Libre2Commands.FRAM_BLOCKS * BLOCK_SIZE)
        var block = 0
        var ok = true
        while (ok && block < Libre2Commands.FRAM_BLOCKS) {
            val count = minOf(Libre2Commands.BLOCKS_PER_READ, Libre2Commands.FRAM_BLOCKS - block)
            val chunk = Libre2Commands.parseBlocks(tag.transceive(Libre2Commands.readBlocks(block, count)), count)
            if (chunk == null) {
                ok = false
            } else {
                chunk.copyInto(image, block * BLOCK_SIZE)
                block += count
            }
        }
        return if (ok) image else null
    }
}
