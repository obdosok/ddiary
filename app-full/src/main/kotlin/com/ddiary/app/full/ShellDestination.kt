package com.ddiary.app.full

import com.ddiary.ui.screen.composer.ComposerViewModel
import androidx.lifecycle.ViewModelProvider
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R
import com.ddiary.ui.shell.BottomBarConfig
import com.ddiary.ui.shell.BottomBarItem
import com.ddiary.ui.shell.LevelABottomBarItems

/** Destinations of the full shell in bar order (docs/specs/ui/0013-home-and-app-shell.md). */
internal enum class ShellDestination(val barItem: BottomBarItem) {
    HOME(LevelABottomBarItems.home),
    HISTORY(LevelABottomBarItems.history),
    ANALYTICS(
        BottomBarItem(
            key = "analytics",
            labelRes = R.string.analytics_title,
            iconRes = R.drawable.ic_nav_analytics,
        ),
    ),
    SETTINGS(LevelABottomBarItems.settings),
}

/** Per-feature destinations the full shell composes beside the Level A view models. */
internal data class ShellDestinations(
    val chart: ChartDestination,
    val analyticsFactory: ViewModelProvider.Factory,
    val dailyBalanceFactory: ViewModelProvider.Factory,
    val displayUnit: DisplayUnit,
)

internal fun shellBottomBar(
    selected: ShellDestination,
    shellViewModel: ShellViewModel,
    composerViewModel: ComposerViewModel,
) = BottomBarConfig(
    selectedItem = selected.barItem,
    items = ShellDestination.entries.map { it.barItem },
    onItemSelected = { item ->
        ShellDestination.entries.firstOrNull { it.barItem == item }?.let(shellViewModel::onDestinationSelected)
    },
    onAddClicked = composerViewModel::onOpened,
)
