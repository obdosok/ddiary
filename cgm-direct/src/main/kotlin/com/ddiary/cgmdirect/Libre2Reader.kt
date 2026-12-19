package com.ddiary.cgmdirect

import android.nfc.Tag
import android.nfc.tech.NfcV
import com.ddiary.common.Clock
import java.io.IOException

private const val CODE_TAG_FAILED = "cgm_direct.tag_read_failed"
private const val CODE_STORE_FAILED = "cgm_direct.transport_store_failed"

/**
 * Reads a Libre 2 over NFC-V and decodes it through OOP2 (spec 0008 items 1–4). [read] is blocking
 * and meant for the reader-mode binder thread; it only scans. [enableStreaming] is the separate
 * step after the user confirmed the takeover (ADR 0011 Section 6).
 */
class Libre2Reader(
    private val bridge: Oop2Bridge,
    private val transportStore: SensorTransportStore,
    private val clock: Clock,
    private val log: CgmLog,
) {
    private val lastScans = mutableMapOf<SensorSerial, LastScan>()

    fun canRead(tag: Tag): Boolean = canRead(tag.techList)

    fun canRead(techList: Array<String>): Boolean = NfcV::class.java.name in techList

    fun read(tag: Tag): List<DirectCgmEvent> =
        withTag(tag) { read(it) } ?: listOf(ScanEvents.refused(RefusalReason.TagReadFailed))

    fun read(transceiver: TagTransceiver): List<DirectCgmEvent> = try {
        scan(transceiver)
    } catch (e: IOException) {
        log.event(CODE_TAG_FAILED, error = e)
        listOf(ScanEvents.refused(RefusalReason.TagReadFailed))
    }

    /** Null when streaming is enabled and its transport state stored; otherwise the reason it was not. */
    fun enableStreaming(tag: Tag): RefusalReason? =
        withTag(tag) { enableStreaming(it) } ?: RefusalReason.TagReadFailed

    fun enableStreaming(transceiver: TagTransceiver): RefusalReason? = try {
        StreamingSetup(bridge, transportStore, log)
            .enable(transceiver, lastScans[SensorSerial.fromTagId(transceiver.tagId)])
    } catch (e: IOException) {
        log.event(CODE_TAG_FAILED, error = e)
        RefusalReason.TagReadFailed
    }

    private fun <T> withTag(tag: Tag, block: (TagTransceiver) -> T): T? = try {
        NfcVTag.open(tag)?.use(block)
    } catch (e: IOException) {
        log.event(CODE_TAG_FAILED, error = e)
        null
    }

    private fun scan(tag: TagTransceiver): List<DirectCgmEvent> {
        val patchInfo = TagIo.patchInfo(tag)
        val fram = if (patchInfo?.isSupported == true) TagIo.fram(tag) else null
        return when {
            patchInfo == null || (patchInfo.isSupported && fram == null) -> failedTag()
            !patchInfo.isSupported -> listOf(ScanEvents.refused(RefusalReason.UnsupportedSensor))
            else -> decode(tag, patchInfo, checkNotNull(fram))
        }
    }

    private fun decode(tag: TagTransceiver, patchInfo: PatchInfo, fram: ByteArray): List<DirectCgmEvent> {
        val serial = SensorSerial.fromTagId(tag.tagId)
        val request = FramRequest(serial, tag.tagId, patchInfo, fram, clock.nowUtcEpochMs(), lastScans[serial])
        return when (val outcome = bridge.decodeFram(request)) {
            is Oop2Outcome.Refused -> listOf(ScanEvents.refused(outcome.reason))
            is Oop2Outcome.Ok -> {
                val image = outcome.value.image
                lastScans[serial] = LastScan(image.ageMinutes, image.captureTimeUtcMs)
                ScanEvents.from(serial, patchInfo.family, outcome.value)
            }
        }
    }

    private fun failedTag(): List<DirectCgmEvent> {
        log.event(CODE_TAG_FAILED)
        return listOf(ScanEvents.refused(RefusalReason.TagReadFailed))
    }

    internal companion object {
        const val STORE_FAILED = CODE_STORE_FAILED
        const val TAG_FAILED = CODE_TAG_FAILED
    }
}
