package com.ddiary.ui.shell

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.ddiary.ui.R

@get:StringRes
internal val ShellDestination.labelRes: Int
    get() = when (this) {
        ShellDestination.HOME -> R.string.nav_home
        ShellDestination.HISTORY -> R.string.nav_history
        ShellDestination.SETTINGS -> R.string.nav_settings
    }

@get:DrawableRes
internal val ShellDestination.iconRes: Int
    get() = when (this) {
        ShellDestination.HOME -> R.drawable.ic_nav_home
        ShellDestination.HISTORY -> R.drawable.ic_nav_history
        ShellDestination.SETTINGS -> R.drawable.ic_nav_settings
    }
