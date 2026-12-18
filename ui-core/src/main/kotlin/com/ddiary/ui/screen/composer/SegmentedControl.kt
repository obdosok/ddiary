package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryDimensions

private val SEGMENT_HEIGHT = 36.dp

/**
 * A compact single-choice control: the selected segment is filled with `primaryContainer` (UI spec 0003 section 2a).
 * A tap on the selected segment is reported too, so a caller may clear the choice. [selectedIndex] null means none.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun segmentedControl(
    labels: List<String>,
    selectedIndex: Int?,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: (Int) -> Boolean = { true },
) {
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = index == selectedIndex,
                onClick = { onSelected(index) },
                enabled = isEnabled(index),
                shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                colors = colors,
                modifier = Modifier.heightIn(min = SEGMENT_HEIGHT),
                contentPadding = PaddingValues(horizontal = DdiaryDimensions.space2),
                label = { Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
        }
    }
}
