package com.ddiary.app.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.ui.screen.chart.ChartViewModel
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.activityDeleteDialogHost
import com.ddiary.ui.screen.composer.composerSnackbarHost
import com.ddiary.ui.screen.history.HistoryActions
import com.ddiary.ui.screen.history.HistoryActivityActions
import com.ddiary.ui.screen.history.HistoryViewModel
import com.ddiary.ui.screen.history.historyScreen
import com.ddiary.ui.screen.home.HomeActions
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.homeScreen
import com.ddiary.ui.screen.settings.AiRowSummary
import com.ddiary.ui.screen.settings.WatchServerSetting
import com.ddiary.ui.screen.settings.backgroundActions
import com.ddiary.ui.screen.settings.BasalScheduleUiState
import com.ddiary.ui.screen.settings.BasalScheduleViewModel
import com.ddiary.ui.screen.settings.DataSourcesActions
import com.ddiary.ui.screen.settings.InjectionSitesActions
import com.ddiary.ui.screen.settings.NfcPensActions
import com.ddiary.ui.screen.settings.InsulinEditUiState
import com.ddiary.ui.screen.settings.InsulinEditViewModel
import com.ddiary.ui.screen.settings.SettingsAbout
import com.ddiary.ui.screen.settings.SettingsActions
import com.ddiary.ui.screen.settings.SettingsAppInfo
import com.ddiary.ui.screen.settings.SettingsRoute
import com.ddiary.ui.screen.settings.SiteEditUiState
import com.ddiary.ui.screen.settings.SiteEditViewModel
import com.ddiary.ui.screen.settings.aiSettingsScreen
import com.ddiary.ui.screen.settings.basalScheduleScreen
import com.ddiary.ui.screen.settings.dataSourcesHost
import com.ddiary.ui.screen.settings.errorLogScreen
import com.ddiary.ui.screen.settings.insulinEditForm
import com.ddiary.ui.screen.settings.settingsParentRoute
import com.ddiary.ui.screen.settings.settingsRouteSaver
import com.ddiary.ui.screen.settings.settingsScreen
import com.ddiary.ui.screen.settings.siteEditForm
import com.ddiary.ui.shell.BottomBarConfig
import com.ddiary.ui.shell.shellScaffold

/**
 * Store edition shell: destination state, back handling, the composer sheet, and the Saved snackbar
 * (docs/specs/ui/0013-home-and-app-shell.md). Level B/F destinations stay absent by build-time omission.
 */
@Composable
internal fun appShell(
    homeViewModel: HomeViewModel,
    historyViewModel: HistoryViewModel,
    composerViewModel: ComposerViewModel,
    chart: ChartDestination,
    settings: SettingsViewModels,
) {
    val shellViewModel: ShellViewModel = viewModel()
    val snackbarHostState = remember { SnackbarHostState() }
    dataSourcesHost(settings.dataSources, snackbarHostState)
    val composerState by composerViewModel.state.collectAsStateWithLifecycle()
    if (chartFullscreenRoute(chart, composerViewModel, shellViewModel, composerState.isOpen)) return
    val destination by shellViewModel.destination.collectAsStateWithLifecycle()
    val homeState by homeViewModel.state.collectAsStateWithLifecycle()
    val historyState by historyViewModel.state.collectAsStateWithLifecycle()
    val saveableStateHolder = rememberSaveableStateHolder()
    val settingsRoute = rememberSettingsRoute(destination, composerState.isOpen, settings) {
        if (destination == ShellDestination.HISTORY) historyViewModel.onSearchQueryChanged("")
        shellViewModel.onBack()
    }
    composerSnackbarHost(composerViewModel, snackbarHostState)
    activityDeleteDialogHost(composerViewModel)
    val backgroundSetup = backgroundSetupCard(settings.background, openSources(settingsRoute, shellViewModel))
    shellScaffold(
        bottomBar = BottomBarConfig(
            selectedItem = destination.barItem,
            items = ShellDestination.entries.map { it.barItem },
            onItemSelected = { item ->
                ShellDestination.entries.firstOrNull { it.barItem == item }?.let(shellViewModel::onDestinationSelected)
            },
            onAddClicked = composerViewModel::onOpened,
        ),
        snackbarHostState = snackbarHostState,
    ) { contentPadding ->
        saveableStateHolder.SaveableStateProvider(destination.name) {
            when (destination) {
                ShellDestination.HOME -> homeScreen(
                    state = homeState,
                    actions = HomeActions(
                        onRetryLoad = homeViewModel::onRetryLoad,
                        onBasalAddClick = composerViewModel::onOpenedForBasal,
                        onRefresh = settings.dataSources::onRefresh,
                        onOpenSources = openSources(settingsRoute, shellViewModel),
                        onRecordClick = composerViewModel::onEditOpened,
                        backgroundSetup = backgroundSetup,
                    ),
                    chart = rememberChartCard(chart, composerViewModel),
                    contentPadding = contentPadding,
                    slots = chart.slots,
                )
                ShellDestination.HISTORY -> historyScreen(
                    state = historyState,
                    actions = historyActions(historyViewModel, composerViewModel, chart.viewModel, shellViewModel),
                    contentPadding = contentPadding,
                    onRecordClick = composerViewModel::onEditOpened,
                )
                ShellDestination.SETTINGS ->
                    settingsRouteContent(settingsRoute, settings, contentPadding)
            }
        }
    }
    val openAi = openAiSettings(settingsRoute, shellViewModel)
    composerHost(composerState.isOpen, composerViewModel, chart.viewModel, shellViewModel, openAi)
}

/** Activity rows: manual opens the composer form, imported its details (with Show on chart); both delete. */
private fun historyActions(
    viewModel: HistoryViewModel,
    composerViewModel: ComposerViewModel,
    chart: ChartViewModel,
    shell: ShellViewModel,
) = HistoryActions(
    onRetryLoad = viewModel::onRetryLoad,
    onLoadEarlier = viewModel::onLoadEarlier,
    onSearchQueryChanged = viewModel::onSearchQueryChanged,
    onShowAirShotsChanged = viewModel::onShowAirShotsChanged,
    photoThumbnails = viewModel.photoThumbnails,
    activity = HistoryActivityActions(
        onEdit = composerViewModel.activityForm.editing::onEditOpened,
        onDelete = composerViewModel.activityForm.deleting::onDeleteRequested,
        onShowOnChart = { time -> showOnChart(chart, shell, time) },
    ),
)

private fun openAiSettings(
    settingsRoute: MutableState<SettingsRoute>,
    shellViewModel: ShellViewModel,
): () -> Unit = {
    settingsRoute.value = SettingsRoute.AI
    shellViewModel.onDestinationSelected(ShellDestination.SETTINGS)
}

private fun openSources(
    settingsRoute: MutableState<SettingsRoute>,
    shellViewModel: ShellViewModel,
): () -> Unit = {
    settingsRoute.value = SettingsRoute.LIST
    shellViewModel.onDestinationSelected(ShellDestination.SETTINGS)
}

@Composable
private fun settingsRouteContent(
    route: MutableState<SettingsRoute>,
    settings: SettingsViewModels,
    contentPadding: PaddingValues,
) {
    val startScrollState = rememberScrollState()
    when (val current = route.value) {
        is SettingsRoute.InsulinEdit -> insulinEditForm(
            viewModel = settings.insulinEdit,
            insulinId = current.insulinId,
            onReturnToCatalog = { route.value = SettingsRoute.CATALOG },
            contentPadding = contentPadding,
        )
        is SettingsRoute.SiteEdit -> siteEditForm(
            viewModel = settings.siteEdit,
            siteId = current.siteId,
            onReturnToSites = { route.value = SettingsRoute.SITES },
            contentPadding = contentPadding,
        )
        SettingsRoute.BASAL_SCHEDULE -> basalScheduleScreen(
            viewModel = settings.basalSchedule,
            contentPadding = contentPadding,
            onNavigateBack = { route.value = SettingsRoute.INSULINS },
        )
        SettingsRoute.AI -> aiSettingsScreen(
            viewModel = settings.aiSettings,
            contentPadding = contentPadding,
            onNavigateBack = { route.value = SettingsRoute.LIST },
        )
        SettingsRoute.ERROR_LOG -> errorLogScreen(
            viewModel = settings.errorLog,
            contentPadding = contentPadding,
        )
        is SettingsRoute.Screen -> settingsDestination(
            settings = settings,
            route = current,
            onRouteChange = { route.value = it },
            startScrollState = startScrollState,
            contentPadding = contentPadding,
        )
    }
}

@Composable
private fun settingsDestination(
    settings: SettingsViewModels,
    route: SettingsRoute.Screen,
    onRouteChange: (SettingsRoute) -> Unit,
    startScrollState: ScrollState,
    contentPadding: PaddingValues,
) {
    val state by settings.settings.state.collectAsStateWithLifecycle()
    val catalogState by settings.insulinCatalog.state.collectAsStateWithLifecycle()
    val sitesState by settings.sites.state.collectAsStateWithLifecycle()
    val dataSourcesState by settings.dataSources.state.collectAsStateWithLifecycle()
    val aiState by settings.aiSettings.state.collectAsStateWithLifecycle()
    val backgroundState by settings.background.state.collectAsStateWithLifecycle()
    val watchState by settings.background.watch.updates.collectAsStateWithLifecycle(WatchServerSetting())
    val nfcPensState by settings.nfcPens.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { settings.nfcPens.onResumed() }
    val context = LocalContext.current
    val application = context.applicationContext as DdiaryApplication
    settingsScreen(
        state = state.copy(
            catalog = catalogState,
            sites = sitesState,
            dataSources = dataSourcesState,
            healthConnect = settings.healthConnect.state,
            ai = AiRowSummary(aiState.setUpProvider),
            background = backgroundState.copy(watch = watchState),
            nfcPens = nfcPensState,
        ),
        actions = SettingsActions(
            onDisplayUnitSelected = settings.settings::onDisplayUnitSelected,
            onLanguageClick = { openAppLanguageSettings(context) },
            onRouteChange = onRouteChange,
            onInsulinEdit = { onRouteChange(SettingsRoute.InsulinEdit(it)) },
            sites = InjectionSitesActions(
                onAddClick = { onRouteChange(SettingsRoute.SiteEdit(null)) },
                onSiteClick = { id -> onRouteChange(SettingsRoute.SiteEdit(id)) },
                onDefaultRowClick = settings.sites::onDefaultRowClick,
                onDefaultSelected = settings.sites::onDefaultSelected,
                onDefaultDismiss = settings.sites::onDefaultPickerDismissed,
            ),
            dataSources = DataSourcesActions(
                onRefresh = settings.dataSources::onRefresh,
                onReview = settings.dataSources::onReviewClicked,
            ),
            healthConnect = settings.healthConnect.actions,
            background = backgroundActions(settings.background),
            nfcPens = nfcPensActions(settings.nfcPens, application.pen.nfcPens.nfcSystem),
        ),
        route = route,
        appInfo = SettingsAppInfo(
            language = currentSettingsLanguage(context),
            about = SettingsAbout(
                appName = stringResource(R.string.app_name),
                versionText = appVersionText(context),
            ),
            startScroll = startScrollState,
        ),
        contentPadding = contentPadding,
    )
}

@Composable
private fun rememberSettingsRoute(
    destination: ShellDestination,
    composerOpen: Boolean,
    settings: SettingsViewModels,
    onBack: () -> Unit,
): MutableState<SettingsRoute> {
    val editState by settings.insulinEdit.state.collectAsStateWithLifecycle()
    val siteEditState by settings.siteEdit.state.collectAsStateWithLifecycle()
    val basalState by settings.basalSchedule.state.collectAsStateWithLifecycle()
    val settingsRoute = rememberSaveable(stateSaver = settingsRouteSaver()) {
        mutableStateOf<SettingsRoute>(SettingsRoute.LIST)
    }
    BackHandler(enabled = destination != ShellDestination.HOME && !composerOpen) {
        val route = settingsRoute.value
        if (destination != ShellDestination.SETTINGS) {
            onBack()
            return@BackHandler
        }
        when (route) {
            is SettingsRoute.InsulinEdit -> handleInsulinEditBack(settings.insulinEdit, editState)
            is SettingsRoute.SiteEdit -> handleSiteEditBack(settings.siteEdit, siteEditState)
            SettingsRoute.BASAL_SCHEDULE ->
                if (!handleBasalScheduleBack(settings.basalSchedule, basalState)) {
                    settingsRoute.value = SettingsRoute.INSULINS
                }
            SettingsRoute.AI, SettingsRoute.ERROR_LOG ->
                settingsRoute.value = settingsParentRoute(route) ?: SettingsRoute.LIST
            is SettingsRoute.Screen -> settingsParentRoute(route)?.let { settingsRoute.value = it } ?: onBack()
        }
    }
    return settingsRoute
}

private fun handleInsulinEditBack(viewModel: InsulinEditViewModel, state: InsulinEditUiState) {
    when {
        state.discardDialogVisible -> viewModel.onDiscardAnswered(false)
        state.hideDialogVisible -> viewModel.onHideAction(InsulinEditViewModel.HideAction.CANCEL)
        else -> viewModel.onBackRequested()
    }
}

private fun handleSiteEditBack(viewModel: SiteEditViewModel, state: SiteEditUiState) {
    when {
        state.discardDialogVisible -> viewModel.onDiscardAnswered(false)
        state.hideDialogVisible -> viewModel.onHideAction(SiteEditViewModel.HideAction.CANCEL)
        else -> viewModel.onBackRequested()
    }
}

private fun handleBasalScheduleBack(viewModel: BasalScheduleViewModel, state: BasalScheduleUiState): Boolean =
    when {
        state.discardDialogVisible -> {
            viewModel.onDiscardDecision(keepEditing = true)
            true
        }
        else -> viewModel.onBackRequested()
    }
