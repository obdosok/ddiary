package com.ddiary.cgmdirect

import java.io.IOException

/** Enable streaming (spec 0008 item 4): OOP2 credentials, unlock written to the tag, transport state stored. */
internal class StreamingSetup(
    private val bridge: Oop2Bridge,
    private val store: SensorTransportStore,
    private val log: CgmLog,
) {
    @Throws(IOException::class)
    fun enable(tag: TagTransceiver): RefusalReason? {
        val patchInfo = TagIo.patchInfo(tag)
        return when {
            patchInfo == null -> tagFailed()
            !patchInfo.isSupported -> RefusalReason.UnsupportedSensor
            else -> unlock(tag, patchInfo)
        }
    }

    private fun unlock(tag: TagTransceiver, patchInfo: PatchInfo): RefusalReason? {
        val serial = SensorSerial.fromTagId(tag.tagId)
        val index = try {
            store.load()?.takeIf { it.serial == serial }?.connectionIndex ?: 0
        } catch (e: IOException) {
            return storeFailed(e)
        }
        val request = CredentialsRequest(serial, tag.tagId, patchInfo, index)
        return when (val outcome = bridge.requestCredentials(request)) {
            is Oop2Outcome.Refused -> outcome.reason
            is Oop2Outcome.Ok -> start(tag, serial, patchInfo, index, outcome.value)
        }
    }

    @Throws(IOException::class)
    private fun start(
        tag: TagTransceiver,
        serial: SensorSerial,
        patchInfo: PatchInfo,
        index: Int,
        credentials: Oop2Credentials,
    ): RefusalReason? {
        val reply = tag.transceive(Libre2Commands.enableStreaming(tag.tagId, credentials.nfcUnlock))
        val mac = Libre2Commands.parseMac(reply)
        if (mac == null) return tagFailed()
        val window = UnlockWindow(index, credentials.loginBuffers)
        return save(SensorTransport(serial, tag.tagId, patchInfo.bytes(), mac, index, window))
    }

    private fun save(transport: SensorTransport): RefusalReason? = try {
        store.save(transport)
        null
    } catch (e: IOException) {
        storeFailed(e)
    }

    private fun tagFailed(): RefusalReason {
        log.event(Libre2Reader.TAG_FAILED)
        return RefusalReason.TagReadFailed
    }

    private fun storeFailed(error: IOException): RefusalReason {
        log.event(Libre2Reader.STORE_FAILED, error = error)
        return RefusalReason.StorageFailed
    }
}
