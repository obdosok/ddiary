package com.ddiary.app.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.common.AppLocale
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.locale.resolveLocale
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerViewModelFactory
import com.ddiary.ui.screen.history.HistoryViewModel
import com.ddiary.ui.screen.history.historyViewModelFactory
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.homeViewModelFactory
import com.ddiary.ui.theme.DdiaryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The composition root resolves the device locale and the EP01 display unit, so the
        // :ui-core state holders never read either (docs/specs/0006-ui-core.md).
        val locale = resolveLocale(AppLocale.SystemDefault, resources.configuration.locales[0])
        val homeDependencies = (application as DdiaryApplication).home
        val historyDependencies = (application as DdiaryApplication).history
        val composerDependencies = (application as DdiaryApplication).composer
        val homeFactory = homeViewModelFactory(
            resources = resources,
            dependencies = homeDependencies,
            locale = locale,
            displayUnit = DisplayUnit.MG_DL,
        )
        val historyFactory = historyViewModelFactory(
            resources = resources,
            dependencies = historyDependencies,
            locale = locale,
            displayUnit = DisplayUnit.MG_DL,
        )
        val composerFactory = composerViewModelFactory(
            resources = resources,
            dependencies = composerDependencies,
            locale = locale,
            displayUnit = DisplayUnit.MG_DL,
        )
        setContent {
            DdiaryTheme {
                val home: HomeViewModel = viewModel(factory = homeFactory)
                val history: HistoryViewModel = viewModel(factory = historyFactory)
                val composer: ComposerViewModel = viewModel(factory = composerFactory)
                appShell(home, history, composer)
            }
        }
    }
}
