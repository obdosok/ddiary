package com.ddiary.platform.nfcpen.wire

/** ISO 7816-4 Type 4 Tag command APDUs (spec 0005 5.1). */
object Type4Commands {
    private const val OFFSET_MAX = 0xFFFF
    private const val DATA_MAX = 0xFF
    private const val BYTE_BITS = 8
    private const val CLA = 0x00
    private const val INS_SELECT = 0xA4
    private const val INS_READ_BINARY = 0xB0
    private const val INS_UPDATE_BINARY = 0xD6
    private const val P1_BY_AID = 0x04
    private const val P1_BY_FILE_ID = 0x00
    private const val P2_DEFAULT = 0x00
    private const val P2_NO_FCI = 0x0C
    private const val AID_LENGTH = 0x07
    private const val AID_04 = 0xD2
    private const val AID_05 = 0x76
    private const val AID_06 = 0x00
    private const val AID_07 = 0x00
    private const val AID_08 = 0x85
    private const val AID_09 = 0x01
    private const val AID_10 = 0x01
    private const val FILE_ID_LENGTH = 0x02
    private const val FILE_ID_CC_HIGH = 0xE1
    private const val FILE_ID_CC_LOW = 0x03
    private const val FILE_ID_NDEF_LOW = 0x04

    fun selectNdefApplication(): ByteArray = byteArrayOf(
        CLA.toByte(),
        INS_SELECT.toByte(),
        P1_BY_AID.toByte(),
        P2_DEFAULT.toByte(),
        AID_LENGTH.toByte(),
        AID_04.toByte(),
        AID_05.toByte(),
        AID_06.toByte(),
        AID_07.toByte(),
        AID_08.toByte(),
        AID_09.toByte(),
        AID_10.toByte(),
        P2_DEFAULT.toByte(),
    )

    fun selectCapabilityContainer(): ByteArray = byteArrayOf(
        CLA.toByte(),
        INS_SELECT.toByte(),
        P1_BY_FILE_ID.toByte(),
        P2_NO_FCI.toByte(),
        FILE_ID_LENGTH.toByte(),
        FILE_ID_CC_HIGH.toByte(),
        FILE_ID_CC_LOW.toByte(),
    )

    fun selectNdefFile(): ByteArray = byteArrayOf(
        CLA.toByte(),
        INS_SELECT.toByte(),
        P1_BY_FILE_ID.toByte(),
        P2_NO_FCI.toByte(),
        FILE_ID_LENGTH.toByte(),
        FILE_ID_CC_HIGH.toByte(),
        FILE_ID_NDEF_LOW.toByte(),
    )

    fun readBinary(offset: Int, length: Int): ByteArray {
        require(offset in 0..OFFSET_MAX) { "READ BINARY offset does not fit u16" }
        require(length in 1..DATA_MAX) { "READ BINARY length does not fit u8" }
        return byteArrayOf(
            CLA.toByte(),
            INS_READ_BINARY.toByte(),
            (offset ushr BYTE_BITS).toByte(),
            offset.toByte(),
            length.toByte(),
        )
    }

    fun updateBinary(offset: Int, data: ByteArray): ByteArray {
        require(offset in 0..OFFSET_MAX) { "UPDATE BINARY offset does not fit u16" }
        require(data.size in 1..DATA_MAX) { "UPDATE BINARY data does not fit u8" }
        return byteArrayOf(
            CLA.toByte(),
            INS_UPDATE_BINARY.toByte(),
            (offset ushr BYTE_BITS).toByte(),
            offset.toByte(),
            data.size.toByte(),
        ) + data
    }
}
