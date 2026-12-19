package com.ddiary.platform.nfcpen.wire

/**
 * IEEE 11073-20601 DATA APDU carried in a PRST body: octet-string length, invoke id, data choice, data length,
 * data (spec 0005 5.1).
 */
sealed interface DataApdu {
    data class Decoded(val invokeId: Int, val choice: Int, val data: ByteArray) : DataApdu

    data class Malformed(val reason: Reason) : DataApdu

    enum class Reason { TooShort, LengthOverrun, TrailingBytes, LengthMismatch }

    companion object {
        const val CONFIRMED_EVENT_REPORT = 0x0101
        const val CONFIRMED_EVENT_REPORT_RESPONSE = 0x0201
        const val GET = 0x0103
        const val GET_RESPONSE = 0x0203
        const val CONFIRMED_ACTION = 0x0107
        const val CONFIRMED_ACTION_RESPONSE = 0x0207

        private const val OCTET_HEADER_SIZE = 6
        private const val TOTAL_HEADER_SIZE = 8
        private const val LENGTH_FIELD_SIZE = 2
        private const val BYTE_BITS = 8
        private const val U16_MAX = 0xFFFF

        fun encode(invokeId: Int, choice: Int, data: ByteArray): ByteArray {
            require(invokeId in 0..U16_MAX) { "invoke id does not fit u16" }
            require(choice in 0..U16_MAX) { "data choice does not fit u16" }
            require(data.size <= U16_MAX - OCTET_HEADER_SIZE) { "data does not fit the PRST octet string" }
            val octetLength = OCTET_HEADER_SIZE + data.size
            return byteArrayOf(
                (octetLength ushr BYTE_BITS).toByte(),
                octetLength.toByte(),
                (invokeId ushr BYTE_BITS).toByte(),
                invokeId.toByte(),
                (choice ushr BYTE_BITS).toByte(),
                choice.toByte(),
                (data.size ushr BYTE_BITS).toByte(),
                data.size.toByte(),
            ) + data
        }

        fun parse(bytes: ByteArray): DataApdu {
            val reader = ByteReader(bytes)
            val octetLength = reader.readU16()
            val invokeId = reader.readU16()
            val choice = reader.readU16()
            val dataLength = reader.readU16()
            return when {
                octetLength == null || invokeId == null -> Malformed(Reason.TooShort)
                choice == null || dataLength == null -> Malformed(Reason.TooShort)
                octetLength < OCTET_HEADER_SIZE -> Malformed(Reason.TooShort)
                octetLength > bytes.size - LENGTH_FIELD_SIZE -> Malformed(Reason.LengthOverrun)
                octetLength < bytes.size - LENGTH_FIELD_SIZE -> Malformed(Reason.TrailingBytes)
                dataLength != octetLength - OCTET_HEADER_SIZE -> Malformed(Reason.LengthMismatch)
                else -> Decoded(invokeId, choice, bytes.copyOfRange(TOTAL_HEADER_SIZE, bytes.size))
            }
        }
    }
}
