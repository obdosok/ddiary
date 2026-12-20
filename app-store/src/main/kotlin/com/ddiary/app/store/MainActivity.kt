package com.ddiary.app.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.common.AppLocale
import com.ddiary.ui.locale.resolveLocale
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerViewModelFactory
import com.ddiary.ui.screen.history.HistoryViewModel
import com.ddiary.ui.screen.history.historyViewModelFactory
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.homeViewModelFactory
import com.ddiary.ui.screen.pen.penSheet
import com.ddiary.ui.screen.settings.AiSettingsViewModel
import com.ddiary.ui.screen.settings.BackgroundSettingsViewModel
import com.ddiary.ui.screen.settings.BasalScheduleViewModel
import com.ddiary.ui.screen.settings.DataSourcesViewModel
import com.ddiary.ui.screen.settings.ErrorLogViewModel
import com.ddiary.ui.screen.settings.InjectionSitesViewModel
import com.ddiary.ui.screen.settings.InsulinCatalogViewModel
import com.ddiary.ui.screen.settings.InsulinEditViewModel
import com.ddiary.ui.screen.settings.NfcPensViewModel
import com.ddiary.ui.screen.settings.SettingsDependencies
import com.ddiary.ui.screen.settings.SettingsViewModel
import com.ddiary.ui.screen.settings.SiteEditViewModel
import com.ddiary.ui.screen.settings.aiSettingsViewModelFactory
import com.ddiary.ui.screen.settings.backgroundSettingsViewModelFactory
import com.ddiary.ui.screen.settings.errorLogViewModelFactory
import com.ddiary.ui.screen.settings.nfcPensViewModelFactory
import com.ddiary.ui.screen.settings.basalScheduleViewModelFactory
import com.ddiary.ui.screen.settings.injectionSitesViewModelFactory
import com.ddiary.ui.screen.settings.insulinCatalogViewModelFactory
import com.ddiary.ui.screen.settings.insulinEditViewModelFactory
import com.ddiary.ui.screen.settings.settingsViewModelFactory
import com.ddiary.ui.screen.settings.siteEditViewModelFactory
import com.ddiary.ui.theme.DdiaryTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val nfcReaderMode = NfcReaderMode(this) { tag -> (application as DdiaryApplication).pen.router.onTag(tag) }

    override fun onResume() {
        super.onResume()
        nfcReaderMode.enable()
    }

    override fun onPause() {
        nfcReaderMode.disable()
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The composition root resolves the device locale (docs/specs/0006-ui-core.md); view models
        // are keyed by unit and locale because both are baked into their factories and resources.
        val locale = resolveLocale(AppLocale.SystemDefault, resources.configuration.locales[0])
        val application = application as DdiaryApplication
        val homeDependencies = application.home
        val composerDependencies = application.composer
        val displayUnitFlow = application.settings.observeDisplayUnit()
        val settingsDependencies = application.settingsDependencies()
        setContent {
            DdiaryTheme {
                val displayUnit by displayUnitFlow.collectAsStateWithLifecycle(initialValue = null)
                val unit = displayUnit
                if (unit != null) {
                    val homeFactory = homeViewModelFactory(
                        resources = resources,
                        dependencies = homeDependencies,
                        locale = locale,
                        displayUnit = unit,
                    )
                    val historyFactory = historyViewModelFactory(
                        resources = resources,
                        dependencies = application.history,
                        locale = locale,
                        displayUnit = unit,
                    )
                    val composerFactory = composerViewModelFactory(
                        resources = resources,
                        dependencies = composerDependencies,
                        locale = locale,
                        displayUnit = unit,
                    )
                    val localeKey = "${unit.name}-${locale.toLanguageTag()}"
                    val home: HomeViewModel = viewModel(key = "home-$localeKey", factory = homeFactory)
                    val history: HistoryViewModel =
                        viewModel(key = "history-$localeKey", factory = historyFactory)
                    val composer: ComposerViewModel =
                        viewModel(key = "composer-$localeKey", factory = composerFactory)
                    val settingsViewModels = rememberSettingsViewModels(
                        settingsDependencies, application, locale,
                    )
                    val chart = rememberChartDestination(application, resources, locale, unit)
                    appShell(home, history, composer, chart, settingsViewModels)
                }
                penSheet(application.pen.sheet)
            }
        }
    }
}

@Composable
private fun rememberSettingsViewModels(
    dependencies: SettingsDependencies,
    application: DdiaryApplication,
    locale: Locale,
): SettingsViewModels {
    val settings: SettingsViewModel = viewModel(
        factory = remember(dependencies) { settingsViewModelFactory(dependencies) },
    )
    val catalog: InsulinCatalogViewModel = viewModel(
        key = "insulin-catalog",
        factory = remember(dependencies) { insulinCatalogViewModelFactory(dependencies) },
    )
    val edit: InsulinEditViewModel = viewModel(
        key = "insulin-edit",
        factory = remember(dependencies) { insulinEditViewModelFactory(dependencies) },
    )
    val sites: InjectionSitesViewModel = viewModel(
        key = "injection-sites",
        factory = remember(dependencies) { injectionSitesViewModelFactory(dependencies) },
    )
    val siteEdit: SiteEditViewModel = viewModel(
        key = "site-edit",
        factory = remember(dependencies) { siteEditViewModelFactory(dependencies) },
    )
    val basalSchedule: BasalScheduleViewModel = viewModel(
        key = "basal-schedule-${locale.toLanguageTag()}",
        factory = remember(dependencies, locale) { basalScheduleViewModelFactory(dependencies, locale) },
    )
    val dataSources: DataSourcesViewModel = viewModel(
        key = "data-sources",
        factory = remember(application) { application.dataSourcesViewModelFactory() },
    )
    val aiSettings: AiSettingsViewModel = viewModel(
        key = "ai-settings",
        factory = remember(application) { aiSettingsViewModelFactory(application.ai.settingsDependencies) },
    )
    val background: BackgroundSettingsViewModel = viewModel(
        key = "background-settings",
        factory = remember(application) {
            backgroundSettingsViewModelFactory(application.backgroundSystem, application.logging.clock)
        },
    )
    val errorLog: ErrorLogViewModel = viewModel(
        key = "error-log",
        factory = remember(application) {
            errorLogViewModelFactory(errorLogDependencies(application, application.logging, application.offsetResolver))
        },
    )
    val nfcPens: NfcPensViewModel = viewModel(
        key = "nfc-pens",
        factory = remember(application) { nfcPensViewModelFactory(application.pen.nfcPens) },
    )
    return SettingsViewModels(
        settings, catalog, edit, sites, siteEdit, basalSchedule, dataSources, aiSettings, background, errorLog, nfcPens,
        healthConnect = rememberHealthConnectSource(),
    )
}

private fun DdiaryApplication.settingsDependencies(): SettingsDependencies = SettingsDependencies(
    observeDisplayUnit = settings.observeDisplayUnit,
    updateDisplayUnit = settings.updateDisplayUnit,
    observeInsulinCatalog = settings.observeInsulinCatalog,
    idGenerator = logging.idGenerator,
    addCustomInsulin = settings.addCustomInsulin,
    editCustomInsulin = settings.editCustomInsulin,
    hideCustomInsulin = settings.hideCustomInsulin,
    observeBasalSchedule = basal.observeBasalSchedule,
    saveBasalSchedule = basal.saveBasalSchedule,
    resolveDefaultInsulin = composer.resolveDefaultInsulin,
    observeInjectionSites = settings.observeInjectionSites,
    observeDefaultInjectionSite = settings.observeDefaultInjectionSite,
    setDefaultInjectionSite = settings.setDefaultInjectionSite,
    addCustomSite = settings.addCustomSite,
    renameCustomSite = settings.renameCustomSite,
    hideCustomSite = settings.hideCustomSite,
)
