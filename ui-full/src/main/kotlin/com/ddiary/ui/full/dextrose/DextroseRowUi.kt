package com.ddiary.ui.full.dextrose

/** What the dextrose row draws; [count] 0 means no record in its window and [lastTapMs] is then unused. */
data class DextroseRowUi(
    val tabletGrams: Double?,
    val count: Int,
    val lastTapMs: Long,
    val storageError: Boolean,
)
