package com.ddiary.ui.shell

import com.ddiary.ui.R

/** Level A bottom-bar destination items in display order: Home · History · Settings. */
object LevelABottomBarItems {
    val home = BottomBarItem(
        key = "home",
        labelRes = R.string.nav_home,
        iconRes = R.drawable.ic_nav_home,
    )
    val history = BottomBarItem(
        key = "history",
        labelRes = R.string.nav_history,
        iconRes = R.drawable.ic_nav_history,
    )
    val settings = BottomBarItem(
        key = "settings",
        labelRes = R.string.nav_settings,
        iconRes = R.drawable.ic_nav_settings,
    )

    val all: List<BottomBarItem> = listOf(home, history, settings)
}
