package com.ddiary.cgmdirect

private const val BYTE_MASK = 0xFF

internal fun Byte.toUnsigned(): Int = toInt() and BYTE_MASK

internal fun ByteArray.unsignedLe16(index: Int): Int =
    this[index].toUnsigned() or (this[index + 1].toUnsigned() shl Byte.SIZE_BITS)
