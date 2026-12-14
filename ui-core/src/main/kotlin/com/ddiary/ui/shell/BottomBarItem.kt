package com.ddiary.ui.shell

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/**
 * A bottom-bar destination slot. The labels and icons are resources owned by :ui-core so the apps'
 * shells never reference its R class (docs/specs/ui/0013-home-and-app-shell.md).
 */
data class BottomBarItem(
    val key: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
)
