package com.ddiary.platform.nfcpen.wire

/** NFC Forum PHDC NDEF short record framing: well-known type `PHD`, sequence nibble, inner APDU (spec 0005 5.1). */
sealed interface PhdRecord {
    data class Decoded(val sequence: Int, val inner: ByteArray) : PhdRecord

    data class Malformed(val reason: Reason, val headerNibble: Int? = null) : PhdRecord

    enum class Reason {
        TooShort,
        InvalidHeader,
        InvalidTypeLength,
        WrongType,
        LengthOverrun,
        TrailingBytes,
        InvalidPayloadLength,
        InvalidSequenceByte,
    }

    companion object {
        private const val BASE_HEADER = 0xD1
        private const val IL_BIT = 0x08
        private const val TYPE_LENGTH = 3
        private const val MAX_PAYLOAD = 0xFF
        private const val BYTE_MASK = 0xFF
        private const val SEQUENCE_MASK = 0x0F
        private const val SEQUENCE_PREFIX_MASK = 0xF0
        private const val SEQUENCE_FLAG = 0x80
        private const val MAX_SEQUENCE = 15
        private const val NIBBLE_BITS = 4
        private const val ACK_HEADER = 0xD0
        private val TYPE_PHD = byteArrayOf(0x50, 0x48, 0x44)

        fun encode(sequence: Int, inner: ByteArray): ByteArray {
            require(sequence in 0..MAX_SEQUENCE) { "sequence nibble must be 0..15" }
            require(inner.size + 1 <= MAX_PAYLOAD) { "inner APDU does not fit a short-record payload" }
            return byteArrayOf(
                BASE_HEADER.toByte(),
                TYPE_LENGTH.toByte(),
                (inner.size + 1).toByte(),
                TYPE_PHD[0],
                TYPE_PHD[1],
                TYPE_PHD[2],
                (SEQUENCE_FLAG or sequence).toByte(),
            ) + inner
        }

        fun acknowledgement(): ByteArray = byteArrayOf(ACK_HEADER.toByte(), 0x00, 0x00)

        fun parse(bytes: ByteArray): PhdRecord {
            val reader = ByteReader(bytes)
            val header = reader.readU8()
            val typeLength = reader.readU8()
            val payloadLength = reader.readU8()
            return when {
                header == null || typeLength == null || payloadLength == null -> Malformed(Reason.TooShort)
                header != BASE_HEADER && header != (BASE_HEADER or IL_BIT) -> Malformed(Reason.InvalidHeader)
                else -> parseRecord(reader, header, typeLength, payloadLength)
            }
        }

        private fun parseRecord(
            reader: ByteReader,
            header: Int,
            typeLength: Int,
            payloadLength: Int,
        ): PhdRecord {
            val hasId = (header and IL_BIT) != 0
            val idLength = if (hasId) reader.readU8() else null
            val type = reader.readBytes(typeLength)
            val idFits = idLength == null || reader.skip(idLength)
            val payload = if (idFits && payloadLength > 0) reader.readBytes(payloadLength) else null
            val typeError = typeError(typeLength, type)
            return when {
                hasId && idLength == null -> Malformed(Reason.TooShort)
                typeError != null -> Malformed(typeError)
                !idFits -> Malformed(Reason.LengthOverrun)
                payloadLength < 1 -> Malformed(Reason.InvalidPayloadLength)
                payload == null -> Malformed(Reason.LengthOverrun)
                reader.remaining != 0 -> Malformed(Reason.TrailingBytes)
                else -> decodePayload(payload)
            }
        }

        private fun typeError(typeLength: Int, type: ByteArray?): Reason? = when {
            typeLength != TYPE_LENGTH -> Reason.InvalidTypeLength
            type == null -> Reason.LengthOverrun
            !type.contentEquals(TYPE_PHD) -> Reason.WrongType
            else -> null
        }

        private fun decodePayload(payload: ByteArray): PhdRecord {
            val sequenceByte = payload[0].toInt() and BYTE_MASK
            val prefix = sequenceByte and SEQUENCE_PREFIX_MASK
            // A real pen leaves the flag clear in its own records (spec 0005, D232).
            if (prefix != SEQUENCE_FLAG && prefix != 0) {
                return Malformed(Reason.InvalidSequenceByte, sequenceByte ushr NIBBLE_BITS)
            }
            return Decoded(sequenceByte and SEQUENCE_MASK, payload.copyOfRange(1, payload.size))
        }
    }
}
