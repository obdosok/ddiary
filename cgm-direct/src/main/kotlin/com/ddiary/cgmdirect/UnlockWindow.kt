package com.ddiary.cgmdirect

/** Login buffers for connection index [baseIndex] and the indexes after it; never logged. */
class UnlockWindow(val baseIndex: Int, val buffers: List<ByteArray>) {
    /** One past the last connection index that has a login buffer. */
    val limit: Int get() = baseIndex + buffers.size

    fun loginFor(index: Int): ByteArray? = buffers.getOrNull(index - baseIndex)

    override fun toString(): String = "UnlockWindow(redacted)"
}
