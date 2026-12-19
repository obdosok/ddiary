package com.ddiary.cgmdirect

import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL

private const val MILLIS_PER_MINUTE = 60_000L

/** Turns the OOP2 glucose arrays and the image's ring slots into minute readings (spec 0008 items 8, 12). */
internal object FramReadings {
    /**
     * A slot present in both rings is taken from the trend ring. A slot whose index is outside its
     * array is [ReplyRejection.WrongLength]; any value outside the Level A plausible range rejects
     * the whole reply ([ReplyRejection.ImplausibleValue]). Values are kept exactly as OOP2 gave them.
     */
    fun build(
        serial: SensorSerial,
        image: FramImage,
        trendBg: List<Double>?,
        historicBg: List<Double>?,
    ): Verdict<List<DirectCgmEvent.MinuteReading>> {
        val trend = pick(image.trendSlots, trendBg)
        val history = pick(image.historySlots, historicBg)
        return if (trend == null || history == null) {
            Verdict.Rejected(ReplyRejection.WrongLength)
        } else {
            val values = (history + trend).toMap()
            if (values.values.any { it !in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL }) {
                Verdict.Rejected(ReplyRejection.ImplausibleValue)
            } else {
                Verdict.Accepted(values.toSortedMap().map { (minute, value) -> reading(serial, image, minute, value) })
            }
        }
    }

    private fun pick(slots: List<RingSlot>, values: List<Double>?): List<Pair<Int, Double>>? =
        if (values == null || slots.any { it.index >= values.size }) {
            null
        } else {
            slots.map { it.sensorMinute to values[it.index] }
        }

    private fun reading(serial: SensorSerial, image: FramImage, minute: Int, value: Double) =
        DirectCgmEvent.MinuteReading(
            serial = serial,
            sensorMinute = minute,
            timeUtcMs = image.captureTimeUtcMs - (image.ageMinutes - minute) * MILLIS_PER_MINUTE,
            factoryMgDl = value,
        )
}
