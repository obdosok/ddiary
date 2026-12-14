package com.ddiary.app.full

import com.ddiary.ui.shell.BottomBarItem
import com.ddiary.ui.shell.LevelABottomBarItems

/** Destinations of the full shell; Analytics joins in EP05 (docs/specs/ui/0013-home-and-app-shell.md). */
internal enum class ShellDestination(val barItem: BottomBarItem) {
    HOME(LevelABottomBarItems.home),
    HISTORY(LevelABottomBarItems.history),
    SETTINGS(LevelABottomBarItems.settings),
}
