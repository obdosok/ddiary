package com.ddiary.platform.nfcpen.wire

private const val APDU_CHOICE_AARQ = 0xE200
private const val APDU_CHOICE_AARE = 0xE300
private const val APDU_CHOICE_RLRQ = 0xE400
private const val APDU_CHOICE_RLRE = 0xE500
private const val APDU_CHOICE_ABRT = 0xE600
private const val APDU_CHOICE_PRST = 0xE700

/** IEEE 11073-20601 APDU header: choice `u16` then length `u16` of the rest (spec 0005 5.1). */
sealed interface Apdu {
    data class Decoded(val choice: Choice, val body: ByteArray) : Apdu

    data class Malformed(val reason: Reason) : Apdu

    enum class Choice(val code: Int) {
        AARQ(APDU_CHOICE_AARQ),
        AARE(APDU_CHOICE_AARE),
        RLRQ(APDU_CHOICE_RLRQ),
        RLRE(APDU_CHOICE_RLRE),
        ABRT(APDU_CHOICE_ABRT),
        PRST(APDU_CHOICE_PRST);

        companion object {
            fun fromCode(code: Int): Choice? = entries.firstOrNull { it.code == code }
        }
    }

    enum class Reason { TooShort, UnknownChoice, LengthOverrun, TrailingBytes }

    companion object {
        private const val HEADER_SIZE = 4
        private const val BYTE_BITS = 8
        private const val U16_MAX = 0xFFFF

        fun encode(choice: Choice, body: ByteArray): ByteArray {
            require(body.size <= U16_MAX) { "APDU body does not fit u16" }
            return byteArrayOf(
                (choice.code ushr BYTE_BITS).toByte(),
                choice.code.toByte(),
                (body.size ushr BYTE_BITS).toByte(),
                body.size.toByte(),
            ) + body
        }

        fun parse(bytes: ByteArray): Apdu {
            val reader = ByteReader(bytes)
            val hasHeader = bytes.size >= HEADER_SIZE
            val code = if (hasHeader) reader.readU16() else null
            val length = if (hasHeader) reader.readU16() else null
            val choice = code?.let(Choice::fromCode)
            return when {
                code == null || length == null -> Malformed(Reason.TooShort)
                choice == null -> Malformed(Reason.UnknownChoice)
                length > reader.remaining -> Malformed(Reason.LengthOverrun)
                length < reader.remaining -> Malformed(Reason.TrailingBytes)
                else -> Decoded(choice, bytes.copyOfRange(HEADER_SIZE, bytes.size))
            }
        }
    }
}
