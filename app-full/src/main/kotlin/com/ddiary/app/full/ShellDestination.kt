package com.ddiary.app.full

import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.shell.BottomBarConfig
import com.ddiary.ui.shell.BottomBarItem
import com.ddiary.ui.shell.LevelABottomBarItems

/** Destinations of the full shell; Analytics joins in EP05 (docs/specs/ui/0013-home-and-app-shell.md). */
internal enum class ShellDestination(val barItem: BottomBarItem) {
    HOME(LevelABottomBarItems.home),
    HISTORY(LevelABottomBarItems.history),
    SETTINGS(LevelABottomBarItems.settings),
}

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
