package com.ddiary.app.full

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.diary.MealRepository
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartOpenCallbacks
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.screen.chart.ChartDependencies
import com.ddiary.ui.screen.chart.ChartNavigationAction
import com.ddiary.ui.screen.chart.ChartViewModel
import com.ddiary.ui.screen.chart.chartViewModelFactory
import com.ddiary.ui.screen.chart.fullscreenChartScreen
import com.ddiary.ui.screen.composer.ComposerRepositories
import com.ddiary.ui.screen.home.chartScreenActions
import com.ddiary.ui.screen.home.createChartDisplay
import com.ddiary.ui.time.LocalDateTimeConverter
import java.util.Locale

/** Wires the shared chart state holder, display, and extension slots for one app session. */
data class ChartDestination(
    val viewModel: ChartViewModel,
    val display: ChartDisplay,
    val slots: ChartSlots,
) {
    fun openFullscreen() = viewModel.onChartNavigation(ChartNavigationAction.FullscreenChanged(true))
}

/** Assembles the chart slice around the process repositories and logging ports (ADR 0007). */
internal fun chartSlice(
    repositories: ComposerRepositories,
    mealRepository: MealRepository,
    settingsRepository: SettingsRepository,
    logging: LoggingComponents,
    localDateTimeConverter: LocalDateTimeConverter,
): ChartDependencies = ChartDependencies(
    observeChartWindow = ObserveChartWindowUseCase(repositories.glucose, repositories.insulin, mealRepository),
    observeReadings = ObserveGlucoseReadingsUseCase(repositories.glucose),
    observeDisplayUnit = ObserveDisplayUnitUseCase(settingsRepository),
    idGenerator = logging.idGenerator,
    logger = logging.logger,
    clock = logging.clock,
    localDateTimeConverter = localDateTimeConverter,
)

@Composable
internal fun rememberChartDestination(
    application: DdiaryApplication,
    resources: Resources,
    locale: Locale,
    displayUnit: DisplayUnit,
): ChartDestination {
    val viewModel: ChartViewModel = viewModel(
        key = "chart",
        factory = remember(application) { chartViewModelFactory(application.chart) },
    )
    return ChartDestination(
        viewModel = viewModel,
        display = createChartDisplay(
            resources = resources,
            locale = locale,
            displayUnit = displayUnit,
            clock = application.logging.clock,
            offsetSecondsAt = application.offsetResolver::offsetSecondsAt,
        ),
        slots = rememberLevelBHomeSlots(application.levelB, resources, locale, displayUnit),
    )
}

/**
 * Fullscreen chart route of the shell: the same chart state holder as Home keeps the window, and
 * back returns to Home (UI spec 0006 section 5).
 */
@Composable
internal fun chartFullscreenDestination(
    chart: ChartDestination,
    onOpenSources: () -> Unit,
): Boolean {
    val state by chart.viewModel.state.collectAsStateWithLifecycle()
    if (!state.navigation.fullscreen) return false
    BackHandler { chart.viewModel.onChartNavigation(ChartNavigationAction.FullscreenChanged(false)) }
    fullscreenChartScreen(
        state = state,
        actions = chartScreenActions(chart.viewModel),
        display = chart.display,
        slots = chart.slots,
        callbacks = ChartOpenCallbacks(
            onOpenSources = {
                chart.viewModel.onChartNavigation(ChartNavigationAction.FullscreenChanged(false))
                onOpenSources()
            },
        ),
    )
    return true
}
