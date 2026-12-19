package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.AirShotWindow
import com.ddiary.domain.insulin.InsulinCatalogEntry

/** Immutable state of Settings → NFC pens and the air-shot window control (UI spec 0009 section 2). */
data class NfcPensUiState(
    val pens: List<NfcPenRow> = emptyList(),
    val visibleInsulins: List<InsulinCatalogEntry> = emptyList(),
    val nfc: NfcState = NfcState.ON,
    val airShotWindow: AirShotWindow = AirShotWindow.DEFAULT,
    val dialog: NfcPenDialog? = null,
    val saveError: Boolean = false,
    val nowMs: Long = 0L,
)
