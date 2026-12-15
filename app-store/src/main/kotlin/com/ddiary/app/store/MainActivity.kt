package com.ddiary.app.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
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
import com.ddiary.ui.screen.settings.SettingsDependencies
import com.ddiary.ui.screen.settings.SettingsViewModel
import com.ddiary.ui.screen.settings.settingsViewModelFactory
import com.ddiary.ui.theme.DdiaryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The composition root resolves the device locale (docs/specs/0006-ui-core.md); view models
        // are keyed by unit so a live unit change creates state holders that redraw in the new unit.
        val locale = resolveLocale(AppLocale.SystemDefault, resources.configuration.locales[0])
        val application = application as DdiaryApplication
        val homeDependencies = application.home
        val historyDependencies = application.history
        val composerDependencies = application.composer
        val displayUnitFlow = application.settings.observeDisplayUnit()
        val settingsDependencies = SettingsDependencies(
            observeDisplayUnit = application.settings.observeDisplayUnit,
            updateDisplayUnit = application.settings.updateDisplayUnit,
            idGenerator = application.logging.idGenerator,
        )
        val settingsFactory = settingsViewModelFactory(settingsDependencies)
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
                        dependencies = historyDependencies,
                        locale = locale,
                        displayUnit = unit,
                    )
                    val composerFactory = composerViewModelFactory(
                        resources = resources,
                        dependencies = composerDependencies,
                        locale = locale,
                        displayUnit = unit,
                    )
                    val home: HomeViewModel = viewModel(key = "home-${unit.name}", factory = homeFactory)
                    val history: HistoryViewModel =
                        viewModel(key = "history-${unit.name}", factory = historyFactory)
                    val composer: ComposerViewModel =
                        viewModel(key = "composer-${unit.name}", factory = composerFactory)
                    val settings: SettingsViewModel = viewModel(factory = settingsFactory)
                    appShell(home, history, composer, settings)
                }
            }
        }
    }
}
