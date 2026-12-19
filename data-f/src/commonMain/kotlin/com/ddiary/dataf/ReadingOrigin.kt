package com.ddiary.dataf

/**
 * Where a reading came from. Priority is the declaration order: [BLE] overwrites [NFC_TREND], which
 * overwrites [NFC_HISTORY] for the same minute; the same rule lives in `SensorReading.sq`.
 */
enum class ReadingOrigin(val code: String) {
    BLE("ble"),
    NFC_TREND("nfc_trend"),
    NFC_HISTORY("nfc_history"),
    ;

    companion object {
        fun fromCode(code: String): ReadingOrigin = entries.first { it.code == code }
    }
}
