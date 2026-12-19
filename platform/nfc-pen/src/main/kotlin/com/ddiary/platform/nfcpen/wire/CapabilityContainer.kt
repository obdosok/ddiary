package com.ddiary.platform.nfcpen.wire

/** Type 4 capability container header: lengths, mapping version and maximum read/write sizes (spec 0005 5.1). */
sealed interface CapabilityContainer {
    data class Parsed(
        val cclen: Int,
        val mappingVersion: Int,
        val mle: Int,
        val mlc: Int,
    ) : CapabilityContainer

    data class Malformed(val reason: Reason) : CapabilityContainer

    enum class Reason { TooShort, InvalidCclen, InvalidMaximumSize }

    companion object {
        private const val CC_READ_SIZE = 15
        private const val NLEN_READ_SIZE = 2
        private const val MIN_WRITE_DATA_SIZE = 3

        fun parse(bytes: ByteArray): CapabilityContainer {
            val reader = ByteReader(bytes)
            val cclen = reader.readU16()
            val mappingVersion = reader.readU8()
            val mle = reader.readU16()
            val mlc = reader.readU16()
            return when {
                cclen == null || mappingVersion == null -> Malformed(Reason.TooShort)
                mle == null || mlc == null -> Malformed(Reason.TooShort)
                bytes.size < CC_READ_SIZE -> Malformed(Reason.TooShort)
                cclen < CC_READ_SIZE -> Malformed(Reason.InvalidCclen)
                mle < NLEN_READ_SIZE || mlc < MIN_WRITE_DATA_SIZE -> Malformed(Reason.InvalidMaximumSize)
                else -> Parsed(cclen, mappingVersion, mle, mlc)
            }
        }
    }
}
