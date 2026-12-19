package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.ByteReader

internal fun ByteReader.u8(): Int = readU8() ?: malformed()

internal fun ByteReader.u16(): Int = readU16() ?: malformed()

internal fun ByteReader.u32(): Long = readU32() ?: malformed()

internal fun ByteReader.bytes(count: Int): ByteArray = readBytes(count) ?: malformed()

internal fun ByteReader.prefixed(): ByteArray = readLengthPrefixed() ?: malformed()

internal fun ByteReader.requireEnd() {
    if (remaining != 0) malformed()
}

/** Reads a `u16` length field that must equal the number of bytes left. */
internal fun ByteReader.requireLengthOfRest(length: Int) {
    if (length != remaining) malformed()
}
