package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.notAPen
import com.ddiary.platform.nfcpen.wire.Apdu
import com.ddiary.platform.nfcpen.wire.ByteReader
import com.ddiary.platform.nfcpen.wire.ByteWriter

/** The pen's PHD association information that the manager copies into its answer (spec 0005 5.1 "Association"). */
internal class AssociationInfo(
    val protocolVersion: Long,
    val encodingRules: Int,
    val nomenclatureVersion: Long,
    val functionalUnits: Long,
    val systemId: ByteArray,
)

internal object Association {
    private const val PROTOCOL_20601 = 0x4E79
    private const val SYSTEM_ID_SIZE = 8
    private const val RESULT_ACCEPTED_UNKNOWN_CONFIG = 0x0003
    private const val SYSTEM_TYPE_MANAGER = 0x80000000L
    private const val RELEASE_REASON_NORMAL = 0x0000

    fun decodeRequest(body: ByteArray): AssociationInfo {
        val reader = ByteReader(body)
        reader.u32()
        val count = reader.u16()
        reader.requireLengthOfRest(reader.u16())
        var info: ByteArray? = null
        repeat(count) {
            val protocol = reader.u16()
            val element = reader.prefixed()
            if (protocol == PROTOCOL_20601) info = element
        }
        reader.requireEnd()
        return decodeInformation(info ?: notAPen())
    }

    private fun decodeInformation(element: ByteArray): AssociationInfo {
        val reader = ByteReader(element)
        val protocolVersion = reader.u32()
        val encodingRules = reader.u16()
        val nomenclatureVersion = reader.u32()
        val functionalUnits = reader.u32()
        reader.u32()
        val systemId = reader.prefixed()
        if (systemId.size != SYSTEM_ID_SIZE) notAPen()
        reader.u16()
        reader.u32()
        reader.u16()
        reader.bytes(reader.u16())
        reader.requireEnd()
        return AssociationInfo(protocolVersion, encodingRules, nomenclatureVersion, functionalUnits, systemId)
    }

    fun encodeResponse(info: AssociationInfo): ByteArray {
        val information = ByteWriter()
            .u32(info.protocolVersion)
            .u16(info.encodingRules)
            .u32(info.nomenclatureVersion)
            .u32(info.functionalUnits)
            .u32(SYSTEM_TYPE_MANAGER)
            .lengthPrefixed(info.systemId)
            .u16(0)
            .u32(0)
            .u16(0)
            .u16(0)
            .toByteArray()
        val body = ByteWriter()
            .u16(RESULT_ACCEPTED_UNKNOWN_CONFIG)
            .u16(PROTOCOL_20601)
            .lengthPrefixed(information)
            .toByteArray()
        return Apdu.encode(Apdu.Choice.AARE, body)
    }

    fun encodeRelease(): ByteArray =
        Apdu.encode(Apdu.Choice.RLRQ, ByteWriter().u16(RELEASE_REASON_NORMAL).toByteArray())
}
