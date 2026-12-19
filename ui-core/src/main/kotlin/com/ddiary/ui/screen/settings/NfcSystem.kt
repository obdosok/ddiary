package com.ddiary.ui.screen.settings

/**
 * Port to the phone's NFC adapter, implemented by each app's wiring because `:ui-core` has no
 * platform NFC dependency (ADR 0010).
 */
interface NfcSystem {
    fun read(): NfcState

    fun openNfcSettings()
}
