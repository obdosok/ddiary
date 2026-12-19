package com.ddiary.cgmdirect

private const val EXTRAS = "com.eveningoutpost.dexdrip.Extras"

/** Names of the OOP2 broadcast contract (spec 0008 items 11–12). */
internal object Oop2Wire {
    const val PACKAGE = "com.hg4.oopalgorithm.oopalgorithm2"
    const val EXTRA_JSON = "json"

    const val ACTION_DECODE_FRAM = "com.eveningoutpost.dexdrip.LIBRE_DATA"
    const val ACTION_FRAM_RESULT = "com.eveningoutpost.dexdrip.OOP2_DECODE_FARM_RESULT"
    const val ACTION_ENABLE_STREAMING = "com.eveningoutpost.dexdrip.BLUETOOTH_ENABLE"
    const val ACTION_STREAMING_RESULT = "com.eveningoutpost.dexdrip.OOP2_BLUETOOTH_ENABLE_RESULT"
    const val ACTION_DECODE_BLE = "com.eveningoutpost.dexdrip.LIBRE_BLE_DATA"
    const val ACTION_BLE_RESULT = "com.eveningoutpost.dexdrip.OOP2_DECODE_BLE_RESULT"

    const val EXTRA_PROCESS_ID = "$EXTRAS.LIBRE_RAW_ID"
    const val EXTRA_DATA_BUFFER = "$EXTRAS.DATA_BUFFER"
    const val EXTRA_TIMESTAMP = "$EXTRAS.TIMESTAMP"
    const val EXTRA_SERIAL_NUMBER = "$EXTRAS.LIBRE_SN"
    const val EXTRA_TAG_ID = "TagId"
    const val EXTRA_PATCH_UID = "$EXTRAS.LIBRE_PATCH_UID_BUFFER"
    const val EXTRA_PATCH_INFO = "$EXTRAS.LIBRE_PATCH_INFO_BUFFER"
    const val EXTRA_ENABLE_TIME = "EnableTime"
    const val EXTRA_CONNECTION_INDEX = "ConnectionIndex"
    const val EXTRA_BUFFER_COUNT = "BtUnlockBufferCount"

    const val ENABLE_TIME = 42
    const val BUFFER_COUNT = 2000

    const val JSON_ROW_ID = "ROW_ID"
    const val JSON_DECODED_BUFFER = "DecodedBuffer"
    const val JSON_TIMESTAMP = "$EXTRAS.TIMESTAMP"
    const val JSON_TREND = "TrendBg"
    const val JSON_HISTORY = "HistoricBg"
    const val JSON_NFC_UNLOCK = "NfcUnlockBuffer"
    const val JSON_BT_UNLOCK = "BtUnlockBuffer"
    const val JSON_BT_UNLOCK_ARRAY = "BtUnlockBufferArray"
    const val JSON_DEVICE_NAME = "DeviceName"
    const val DEFAULT_DEVICE_NAME = "ABBOTT"
}
