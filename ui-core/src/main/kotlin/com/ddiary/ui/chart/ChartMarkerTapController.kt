package com.ddiary.ui.chart

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Tap state of chart markers: the open multi-marker menu and the tapped meal readout. */
internal class ChartMarkerTapController {
    var menuTargets by mutableStateOf<List<ChartMarkerTarget>>(emptyList())
        private set
    var mealEvent by mutableStateOf<ChartEvent?>(null)
        private set
    var activitySession by mutableStateOf<ChartActivitySession?>(null)
        private set

    var sleepSession by mutableStateOf<ChartSleepSession?>(null)
        private set
    var activityPoint by mutableStateOf<ChartActivityPoint?>(null)
        private set

    fun onTap(
        hits: List<ChartMarkerTarget>,
        onOpenRecord: (ChartRecordRef) -> Unit,
        point: ChartActivityPoint? = null,
    ) {
        activityPoint = null
        val actionable = hits
            .filter(::chartMarkerIsActionable)
            .sortedWith(compareBy<ChartMarkerTarget> { it.utcMs }.thenBy { it.key })
        when {
            actionable.isEmpty() -> if (point != null) {
                mealEvent = null
                activityPoint = point
            }
            actionable.size == 1 -> activate(actionable.single(), onOpenRecord)
            else -> {
                menuTargets = actionable
                mealEvent = null
            }
        }
    }

    fun select(target: ChartMarkerTarget, onOpenRecord: (ChartRecordRef) -> Unit) {
        menuTargets = emptyList()
        activate(target, onOpenRecord)
    }

    fun dismissMenu() {
        menuTargets = emptyList()
    }

    fun dismissActivity() {
        activitySession = null
    }

    fun dismissSleep() {
        sleepSession = null
    }

    fun clearReadouts() {
        mealEvent = null
        activityPoint = null
    }

    private fun activate(target: ChartMarkerTarget, onOpenRecord: (ChartRecordRef) -> Unit) {
        val ref = chartMarkerRecordRef(target)
        when {
            target is ChartMarkerTarget.Sleep -> {
                mealEvent = null
                sleepSession = target.bar.session
            }
            target is ChartMarkerTarget.Activity -> {
                mealEvent = null
                activitySession = target.span.session
            }
            ref != null -> {
                mealEvent = null
                onOpenRecord(ref)
            }
            else -> chartMarkerMealEvent(target)?.let { meal -> mealEvent = meal }
        }
    }
}
