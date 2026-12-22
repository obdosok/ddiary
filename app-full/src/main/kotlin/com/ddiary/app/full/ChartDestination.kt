package com.ddiary.app.full

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.diary.ObserveActivityWindowUseCase
import com.ddiary.diary.ObserveSleepWindowUseCase
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.chart.ChartActivityCallbacks
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartOpenCallbacks
import com.ddiary.ui.chart.ChartRecordRef
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.screen.chart.ChartDependencies
import com.ddiary.ui.screen.chart.ChartNavigationAction
import com.ddiary.ui.screen.chart.ChartViewModel
import com.ddiary.ui.screen.chart.chartViewModelFactory
import com.ddiary.ui.screen.chart.fullscreenChartScreen
import com.ddiary.ui.screen.composer.ComposerRepositories
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.activityDeleteDialogHost
import com.ddiary.ui.screen.composer.composerSheet
import com.ddiary.ui.screen.composer.composerSnackbarHost
import com.ddiary.ui.screen.home.HomeChart
import com.ddiary.ui.screen.home.chartScreenActions
import com.ddiary.ui.screen.home.createChartDisplay
import com.ddiary.ui.screen.home.rememberHomeChart
import com.ddiary.ui.theme.DdiaryDimensions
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
    diary: DiaryRepositories,
    settingsRepository: SettingsRepository,
    logging: LoggingComponents,
    localDateTimeConverter: LocalDateTimeConverter,
): ChartDependencies = ChartDependencies(
    observeChartWindow = ObserveChartWindowUseCase(repositories.glucose, repositories.insulin, diary.meals),
    glucoseRepository = repositories.glucose,
    observeDisplayUnit = ObserveDisplayUnitUseCase(settingsRepository),
    observeActivityWindow = ObserveActivityWindowUseCase(diary.activity),
    observeSleepWindow = ObserveSleepWindowUseCase(diary.sleep),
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
        slots = rememberLevelBHomeSlots(
            application.levelB, resources, locale, displayUnit, application.modelParameters.homeIob,
        ).withForecast(rememberForecastSlot(application, resources, locale, displayUnit))
            .withReminderExtras(remember(application) { dextroseHomeContent(application.dextrose) }),
    )
}

/**
 * Fullscreen chart route of the shell: the same chart state holder as Home keeps the window, and
 * back returns to Home (UI spec 0006 section 5).
 */
@Composable
internal fun chartFullscreenDestination(
    chart: ChartDestination,
    composerOpen: Boolean,
    onOpenSources: () -> Unit,
    onOpenRecord: (ChartRecordRef) -> Unit,
    activity: ChartActivityCallbacks = ChartActivityCallbacks(),
): Boolean {
    val state by chart.viewModel.state.collectAsStateWithLifecycle()
    if (!state.navigation.fullscreen) return false
    BackHandler(enabled = !composerOpen) {
        chart.viewModel.onChartNavigation(ChartNavigationAction.FullscreenChanged(false))
    }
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
            onOpenRecord = onOpenRecord,
            activity = activity,
        ),
    )
    return true
}

@Composable
internal fun rememberChartCard(chart: ChartDestination, composerViewModel: ComposerViewModel): HomeChart =
    rememberHomeChart(
        viewModel = chart.viewModel,
        display = chart.display,
        onFullscreen = chart::openFullscreen,
        onOpenRecord = { ref -> composerViewModel.onEditOpened(ref.id) },
        activity = activityCallbacks(composerViewModel),
    )

/** Edit of a tapped manual session opens the composer editor; Delete asks for the confirmation first. */
private fun activityCallbacks(composerViewModel: ComposerViewModel) = ChartActivityCallbacks(
    onEditActivity = composerViewModel.activityForm.editing::onEditOpened,
    onDeleteActivity = composerViewModel.activityForm.deleting::onDeleteRequested,
)

/** Renders the fullscreen route with the editor shell; a marker tap keeps fullscreen behind it. */
@Composable
internal fun chartFullscreenRoute(
    chart: ChartDestination,
    composerViewModel: ComposerViewModel,
    shellViewModel: ShellViewModel,
    composerOpen: Boolean,
): Boolean {
    val state by chart.viewModel.state.collectAsStateWithLifecycle()
    if (!state.navigation.fullscreen) return false
    val snackbarHostState = remember { SnackbarHostState() }
    composerSnackbarHost(composerViewModel, snackbarHostState)
    activityDeleteDialogHost(composerViewModel)
    Box(modifier = Modifier.fillMaxSize()) {
        chartFullscreenDestination(
            chart = chart,
            composerOpen = composerOpen,
            onOpenSources = { shellViewModel.onDestinationSelected(ShellDestination.SETTINGS) },
            onOpenRecord = { composerViewModel.onEditOpened(it.id) },
            activity = activityCallbacks(composerViewModel),
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(DdiaryDimensions.screenPadding),
        )
        composerHost(composerOpen, composerViewModel, chart.viewModel, shellViewModel) {
            // Settings open on their list: the AI route lives in the shell, which the fullscreen chart replaces.
            chart.viewModel.onChartNavigation(ChartNavigationAction.FullscreenChanged(false))
            shellViewModel.onDestinationSelected(ShellDestination.SETTINGS)
        }
    }
    return true
}

/** Show on chart: leaves fullscreen, focuses Home on the record's time and stored offset. */
internal fun showOnChart(viewModel: ChartViewModel, shell: ShellViewModel, time: EventTime) {
    viewModel.onChartNavigation(ChartNavigationAction.FullscreenChanged(false))
    viewModel.onChartNavigation(ChartNavigationAction.FocusTime(time.utcEpochMs, time.utcOffsetSeconds))
    shell.onDestinationSelected(ShellDestination.HOME)
}

@Composable
internal fun composerHost(
    open: Boolean,
    composerViewModel: ComposerViewModel,
    chart: ChartViewModel,
    shell: ShellViewModel,
    onOpenAiSettings: (() -> Unit)? = null,
) {
    if (!open) return
    composerSheet(
        viewModel = composerViewModel,
        onShowOnChart = { time -> showOnChart(chart, shell, time) },
        onOpenAiSettings = onOpenAiSettings,
    )
}
