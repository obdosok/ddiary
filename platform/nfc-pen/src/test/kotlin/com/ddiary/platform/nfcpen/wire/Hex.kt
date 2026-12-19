package com.ddiary.platform.nfcpen.wire

internal fun hex(text: String): ByteArray =
    text.split(" ").filter { it.isNotEmpty() }.map { it.toInt(16).toByte() }.toByteArray()
