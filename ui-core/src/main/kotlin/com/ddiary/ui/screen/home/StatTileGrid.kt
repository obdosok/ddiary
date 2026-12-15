package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Home stat tiles in spec 0013 order: Insulin, then (EP02b Meal), then Last 24 h. */
@Composable
internal fun statTileGrid(tiles: HomeTilesUi, modifier: Modifier = Modifier) {
    val insulinValue = tiles.insulinDoseText?.let { stringResource(R.string.unit_insulin_value, it) }
        ?: NO_VALUE_PLACEHOLDER
    val last24hValue = tiles.insulinLast24hText?.let { stringResource(R.string.unit_insulin_value, it) }
        ?: NO_VALUE_PLACEHOLDER
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.tileGap),
    ) {
        statTile(
            label = stringResource(R.string.home_tile_insulin),
            valueText = insulinValue,
            secondaryText = tiles.insulinAge?.let { ageText(it) },
            modifier = Modifier.weight(1f),
        )
        statTile(
            label = stringResource(R.string.home_tile_insulin_24h),
            valueText = last24hValue,
            secondaryText = if (tiles.insulinLast24hText != null) {
                stringResource(R.string.home_tile_insulin_24h_secondary)
            } else {
                null
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun statTile(
    label: String,
    valueText: String,
    secondaryText: String?,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val description = listOfNotNull(label, valueText, secondaryText).joinToString(", ")
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = description },
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space3),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Text(text = label, style = typography.meta, color = colors.glucoseUnit)
            Text(text = valueText, style = typography.valueTile, color = colors.glucoseValue)
            if (secondaryText != null) {
                Text(text = secondaryText, style = typography.meta, color = colors.glucoseUnit)
            }
        }
    }
}

private const val NO_VALUE_PLACEHOLDER = "\u2014"
