package com.ddiary.platform.widget

import android.content.Context
import com.ddiary.ui.reading.readingSummaryDisplay
import java.util.Locale
import kotlinx.coroutines.flow.first

/** Reads the latest reading, the 4-hour window and the unit once, as `provideGlance` needs them. */
internal suspend fun loadWidgetState(context: Context, dependencies: WidgetDependencies): WidgetState {
    val nowMs = dependencies.clock.nowUtcEpochMs()
    val latest = dependencies.glucoseRepository.observeLatestReading().first()
    val recent = if (latest == null) {
        emptyList()
    } else {
        dependencies.glucoseRepository
            .observeReadingsBetween(nowMs - WIDGET_WINDOW_MS, nowMs + 1)
            .first()
    }
    val unit = dependencies.settingsRepository.observeDisplayUnit().first()
    val display = readingSummaryDisplay(context.resources, Locale.getDefault(), unit)
    return buildWidgetState(latest, recent, nowMs, display, dependencies.extension())
}
