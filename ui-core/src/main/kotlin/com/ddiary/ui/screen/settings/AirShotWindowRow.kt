package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Column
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
import com.ddiary.domain.insulin.AirShotWindow
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MAX_WINDOW_MINUTES = 5

// The allowed windows are the domain's rule (1, 2, 3, 5), not a second list here.
private val WINDOW_CHOICES = (1..MAX_WINDOW_MINUTES).mapNotNull(AirShotWindow::fromMinutes)

/** Settings → Insulins → Air-shot window: segmented control and caption (UI spec 0009 section 2). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun airShotWindowRow(
    selected: AirShotWindow,
    onSelected: (AirShotWindow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val segmentColors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    Column(modifier = modifier.fillMaxWidth()) {
        settingRow(label = stringResource(R.string.settings_air_shot_window)) {
            SingleChoiceSegmentedButtonRow {
                WINDOW_CHOICES.forEachIndexed { index, window ->
                    SegmentedButton(
                        selected = window == selected,
                        onClick = { onSelected(window) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = WINDOW_CHOICES.size),
                        colors = segmentColors,
                        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                        label = { Text(text = stringResource(R.string.age_minutes, window.minutes)) },
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.settings_air_shot_window_caption),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}
