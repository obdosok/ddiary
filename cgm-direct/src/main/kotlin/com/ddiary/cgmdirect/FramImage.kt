package com.ddiary.cgmdirect

private const val IMAGE_SIZE = 344
private const val STATE_BYTE = 4
private const val TREND_INDEX_BYTE = 26
private const val HISTORY_INDEX_BYTE = 27
private const val AGE_BYTE = 316
private const val TREND_RECORDS = 16
private const val HISTORY_RECORDS = 32
private const val TREND_STEP_MINUTES = 1
private const val HISTORY_STEP_MINUTES = 15
private const val HISTORY_WRITE_DELAY_MINUTES = 3

private class CrcSpan(val region: FramRegion, val start: Int, val size: Int)

private val CRC_SPANS = listOf(
    CrcSpan(FramRegion.Header, start = 0, size = 24),
    CrcSpan(FramRegion.Body, start = 24, size = 296),
    CrcSpan(FramRegion.Footer, start = 320, size = 24),
)

/** Validated view of a decrypted 344-byte Libre 2 FRAM image (spec 0008 items 5–8). */
class FramImage private constructor(
    val state: SensorState,
    val ageMinutes: Int,
    val captureTimeUtcMs: Long,
    val trendSlots: List<RingSlot>,
    val historySlots: List<RingSlot>,
) {
    companion object {
        /**
         * Checks length, the three CRC regions and the ring write indexes, then reads state, age and rings.
         *
         * Trend: the record before the write index is the newest and belongs to [ageMinutes]; each
         * earlier record is one minute older. History: the newest record (before the write index) is
         * placed at `floor((ageMinutes − 3) / 15) × 15`, because the sensor writes it a few minutes
         * after each 15-minute boundary; each earlier record is 15 minutes older. Slots with a
         * negative minute are dropped. Slots are ordered oldest first.
         */
        fun parse(decrypted: ByteArray, captureTimeUtcMs: Long): FramParseResult {
            val rejection = findRejection(decrypted)
            return if (rejection != null) {
                FramParseResult.Rejected(rejection)
            } else {
                FramParseResult.Parsed(build(decrypted, captureTimeUtcMs))
            }
        }

        private fun findRejection(image: ByteArray): FramRejection? = when {
            image.size != IMAGE_SIZE -> FramRejection.WrongLength(image.size)
            else -> crcRejection(image) ?: ringRejection(image)
        }

        private fun crcRejection(image: ByteArray): FramRejection? =
            CRC_SPANS.firstOrNull { !Libre2Crc.check(image, it.start, it.size) }
                ?.let { FramRejection.BadCrc(it.region) }

        private fun ringRejection(image: ByteArray): FramRejection? {
            val trendNext = image[TREND_INDEX_BYTE].toUnsigned()
            val historyNext = image[HISTORY_INDEX_BYTE].toUnsigned()
            return when {
                trendNext >= TREND_RECORDS -> FramRejection.BadRingIndex(FramRing.Trend, trendNext)
                historyNext >= HISTORY_RECORDS -> FramRejection.BadRingIndex(FramRing.History, historyNext)
                else -> null
            }
        }

        private fun build(image: ByteArray, captureTimeUtcMs: Long): FramImage {
            val age = image.unsignedLe16(AGE_BYTE)
            val trend = slots(TREND_RECORDS, image[TREND_INDEX_BYTE].toUnsigned(), age, TREND_STEP_MINUTES)
            val newestHistoryMinute =
                (age - HISTORY_WRITE_DELAY_MINUTES).coerceAtLeast(0) / HISTORY_STEP_MINUTES * HISTORY_STEP_MINUTES
            val historyNext = image[HISTORY_INDEX_BYTE].toUnsigned()
            val history = slots(HISTORY_RECORDS, historyNext, newestHistoryMinute, HISTORY_STEP_MINUTES)
            return FramImage(SensorState.fromByte(image[STATE_BYTE]), age, captureTimeUtcMs, trend, history)
        }

        private fun slots(records: Int, next: Int, newestMinute: Int, step: Int): List<RingSlot> =
            (records - 1 downTo 0).mapNotNull { back ->
                val minute = newestMinute - back * step
                if (minute < 0) null else RingSlot(minute, ((next - 1 - back) % records + records) % records)
            }
    }
}
