package com.ddiary.cgmdirect

/** Parsed FRAM decode reply (spec 0008 item 12). */
internal class Oop2FramReply(
    val rowId: Int,
    val decodedBuffer: ByteArray?,
    val trendBg: List<Double>?,
    val historicBg: List<Double>?,
) {
    override fun toString(): String = "Oop2FramReply(redacted)"
}
