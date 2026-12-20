package com.ddiary.ui.screen.composer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

/** Segmented form tabs of the composer sheet (docs/specs/ui/0013-home-and-app-shell.md section 2). */
@Composable
internal fun typeTabs(
    selected: ComposerTab,
    onSelected: (ComposerTab) -> Unit,
    enabled: Boolean = true,
) {
    val tabs = ComposerTab.entries
    segmentedControl(
        labels = tabs.map { stringResource(it.labelRes) },
        selectedIndex = tabs.indexOf(selected),
        onSelected = { onSelected(tabs[it]) },
        isEnabled = { enabled },
    )
}

private val ComposerTab.labelRes: Int
    get() = when (this) {
        ComposerTab.MEAL -> R.string.composer_tab_meal
        ComposerTab.INSULIN -> R.string.composer_tab_insulin
        ComposerTab.GLUCOSE -> R.string.composer_tab_glucose
        ComposerTab.ACTIVITY -> R.string.composer_tab_activity
    }
