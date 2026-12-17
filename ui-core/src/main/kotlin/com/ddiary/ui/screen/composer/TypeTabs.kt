package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

/** Segmented form tabs of the composer sheet (docs/specs/ui/0013-home-and-app-shell.md section 2). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun typeTabs(
    selected: ComposerTab,
    onSelected: (ComposerTab) -> Unit,
    enabled: Boolean = true,
) {
    val tabs = ComposerTab.entries
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, tab ->
            SegmentedButton(
                selected = tab == selected,
                onClick = { onSelected(tab) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                colors = colors,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = stringResource(tab.labelRes)) },
            )
        }
    }
}

private val ComposerTab.labelRes: Int
    get() = when (this) {
        ComposerTab.MEAL -> R.string.composer_tab_meal
        ComposerTab.INSULIN -> R.string.composer_tab_insulin
        ComposerTab.GLUCOSE -> R.string.composer_tab_glucose
    }
