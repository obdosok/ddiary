package com.ddiary.ui.chart

import androidx.compose.ui.Modifier
import com.ddiary.ui.extension.ChartSlots

internal data class ChartCanvasRequest(
    val content: ChartCanvasState,
    val modifier: Modifier,
    val slots: ChartSlots,
    val onOpenSources: (() -> Unit)?,
    val navigation: ChartNavigationCallbacks,
    val onOpenRecord: (ChartRecordRef) -> Unit,
    val activity: ChartActivityCallbacks = ChartActivityCallbacks(),
)
