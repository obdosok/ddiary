package com.ddiary.ui.full.dextrose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.text.DateFormat
import java.util.Date

/**
 * Slim Home row in the style of the basal reminder row (UI spec 0014, "Dextrose row", D447): it logs tablets already
 * eaten. Its texts name no amount to eat and carry no forecast.
 */
@Composable
fun dextroseRow(ui: DextroseRowUi, actions: DextroseRowActions, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val title = ui.tabletGrams?.takeIf { ui.count == 0 }
        ?.let { stringResource(R.string.full_dextrose_row, formatGrams(it, locale)) }
        ?: stringResource(R.string.full_dextrose_title)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(start = DdiaryDimensions.space3, end = DdiaryDimensions.space1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Column(modifier = Modifier.weight(1f).padding(vertical = DdiaryDimensions.space2)) {
                Text(text = title, style = typography.body, color = colors.glucoseValue)
                if (ui.count > 0) {
                    Text(text = countLine(ui, locale), style = typography.meta, color = colors.glucoseUnit)
                }
                if (ui.storageError) {
                    Text(
                        text = stringResource(R.string.full_dextrose_save_error),
                        style = typography.meta,
                        color = colors.validationError,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            if (ui.count > 0) rowButton(R.string.full_dextrose_undo, actions.onUndo)
            rowButton(R.string.full_dextrose_add, actions.onAdd)
        }
    }
}

@Composable
private fun countLine(ui: DextroseRowUi, locale: java.util.Locale): String {
    val time = remember(ui.lastTapMs) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ui.lastTapMs)) }
    val grams = formatGrams((ui.tabletGrams ?: 0.0) * ui.count, locale)
    return pluralStringResource(R.plurals.full_dextrose_count, ui.count, ui.count, grams, time)
}

@Composable
private fun rowButton(labelRes: Int, onClick: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .widthIn(min = DdiaryDimensions.minTouchTarget),
    ) {
        Text(text = stringResource(labelRes), style = typography.label)
    }
}
