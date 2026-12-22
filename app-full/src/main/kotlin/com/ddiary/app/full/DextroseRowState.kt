package com.ddiary.app.full

/**
 * What the Home dextrose row draws (UI spec 0014, D447). [count] is 0 when no record is in its 10-minute window;
 * [weightDialog] asks for the tablet weight and [storageError] says the last write failed. No forecast value is here.
 */
internal data class DextroseRowState(
    val visible: Boolean = false,
    val tabletGrams: Double? = null,
    val count: Int = 0,
    val lastTapMs: Long = 0L,
    val weightDialog: Boolean = false,
    val storageError: Boolean = false,
) {
    val totalGrams: Double
        get() = (tabletGrams ?: 0.0) * count
}
