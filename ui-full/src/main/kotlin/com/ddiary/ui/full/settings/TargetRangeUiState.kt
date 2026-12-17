package com.ddiary.ui.full.settings

import com.ddiary.insights.TargetRange

/** Immutable state of the full Settings target-range section and its dialog (UI spec 0014). */
data class TargetRangeUiState(
    val range: TargetRange = TargetRange.DEFAULT,
    val dialog: TargetRangeDialogState? = null,
)
