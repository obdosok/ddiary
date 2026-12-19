package com.ddiary.platform.nfcpen.wire

/** Type 4 response: body followed by status word `SW1 SW2`; only `90 00` succeeds (spec 0005 5.1). */
sealed interface Type4Response {
    data class Success(val body: ByteArray) : Type4Response

    data class Failure(val sw1: Int, val sw2: Int) : Type4Response {
        val statusWord: Int
            get() = (sw1 shl SW1_BITS) or sw2
    }

    data object Truncated : Type4Response

    companion object {
        private const val STATUS_OK = 0x9000
        private const val STATUS_SIZE = 2
        private const val BYTE_MASK = 0xFF
        private const val SW1_BITS = 8

        fun parse(response: ByteArray): Type4Response {
            if (response.size < STATUS_SIZE) return Truncated
            val body = response.copyOfRange(0, response.size - STATUS_SIZE)
            val sw1 = response[response.size - STATUS_SIZE].toInt() and BYTE_MASK
            val sw2 = response[response.size - 1].toInt() and BYTE_MASK
            val statusWord = (sw1 shl SW1_BITS) or sw2
            return if (statusWord == STATUS_OK) Success(body) else Failure(sw1, sw2)
        }
    }
}
