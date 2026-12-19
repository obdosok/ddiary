package com.ddiary.app.full

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag

/**
 * The app's single NFC reader-mode switch: on while the activity is resumed, so a tap works on any
 * screen without an intent filter (ADR 0010 Decision 3). NFC-A covers the pen's ISO-DEP, NFC-V the Libre 2
 * (ADR 0011 Section 6).
 */
internal class NfcReaderMode(private val activity: Activity, private val onTag: (Tag) -> Unit) {
    fun enable() {
        NfcAdapter.getDefaultAdapter(activity)?.enableReaderMode(activity, onTag, READER_FLAGS, null)
    }

    fun disable() {
        NfcAdapter.getDefaultAdapter(activity)?.disableReaderMode(activity)
    }

    private companion object {
        const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
    }
}
