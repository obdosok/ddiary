package com.ddiary.app.full

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.analytics.AnalyticsViewModel
import com.ddiary.ui.full.analytics.analyticsRoute
import com.ddiary.ui.screen.settings.SettingsViewModel

/** Shell entry: the display unit follows the Settings state, like the Settings branch. */
@Composable
internal fun analyticsDestination(
    destinations: ShellDestinations,
    settings: SettingsViewModel,
    contentPadding: PaddingValues,
) {
    val unit = settings.state.collectAsStateWithLifecycle().value.displayUnit
    analyticsContent(destinations.analyticsFactory, unit, contentPadding)
}

/** Analytics destination of the full shell (UI spec 0008, 0013); the screen owns its formatter. */
@Composable
internal fun analyticsContent(
    factory: ViewModelProvider.Factory,
    displayUnit: DisplayUnit,
    contentPadding: PaddingValues,
) {
    val viewModel: AnalyticsViewModel = viewModel(key = "analytics", factory = factory)
    analyticsRoute(viewModel, displayUnit, Modifier.padding(contentPadding))
}
