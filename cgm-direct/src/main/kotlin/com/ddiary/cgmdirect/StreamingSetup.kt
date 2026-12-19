package com.ddiary.cgmdirect

import java.io.IOException

/** Enable streaming (spec 0008 item 4): OOP2 credentials, unlock written to the tag, transport state stored. */
internal class StreamingSetup(
    private val bridge: Oop2Bridge,
    private val store: SensorTransportStore,
    private val log: CgmLog,
) {
    @Throws(IOException::class)
    fun enable(tag: TagTransceiver, scan: LastScan?): RefusalReason? {
        val patchInfo = TagIo.patchInfo(tag)
        return when {
            patchInfo == null -> tagFailed()
            !patchInfo.isSupported -> RefusalReason.UnsupportedSensor
            else -> unlock(tag, patchInfo, scan)
        }
    }

    private fun unlock(tag: TagTransceiver, patchInfo: PatchInfo, scan: LastScan?): RefusalReason? {
        val serial = SensorSerial.fromTagId(tag.tagId)
        val kept = try {
            store.load()?.takeIf { it.serial == serial }
        } catch (e: IOException) {
            return storeFailed(e)
        }
        // An NFC enable resets the sensor's counter; logins start at index 1 (spec 0008 item 18, D236).
        val index = STREAMING_START_INDEX
        val anchor = scan ?: kept?.anchor
        val request = CredentialsRequest(serial, tag.tagId, patchInfo, index)
        return when (val outcome = bridge.requestCredentials(request)) {
            is Oop2Outcome.Refused -> outcome.reason
            is Oop2Outcome.Ok -> start(tag, Enrollment(serial, patchInfo, index, anchor), outcome.value)
        }
    }

    private class Enrollment(
        val serial: SensorSerial,
        val patchInfo: PatchInfo,
        val index: Int,
        val anchor: LastScan?,
    )

    @Throws(IOException::class)
    private fun start(tag: TagTransceiver, enrollment: Enrollment, credentials: Oop2Credentials): RefusalReason? {
        val reply = tag.transceive(Libre2Commands.enableStreaming(tag.tagId, credentials.nfcUnlock))
        val mac = Libre2Commands.parseMac(reply)
        if (mac == null) return tagFailed()
        val window = UnlockWindow(enrollment.index, credentials.loginBuffers)
        val patchBytes = enrollment.patchInfo.bytes()
        val transport = SensorTransport(enrollment.serial, tag.tagId, patchBytes, mac, enrollment.index, window)
        return save(transport.withAnchor(enrollment.anchor))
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

private const val STREAMING_START_INDEX = 1
