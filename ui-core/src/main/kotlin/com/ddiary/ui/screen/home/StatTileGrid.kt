package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Home stat tiles in spec 0013 order: Insulin, then (EP02b Meal), then Last 24 h, then the
 * extra-tile slot as the last equal-width cell of the same row.
 */
@Composable
internal fun statTileGrid(
    tiles: HomeTilesUi,
    modifier: Modifier = Modifier,
    extraTile: (@Composable () -> Unit)? = null,
) {
    val insulinValue = tiles.insulinDoseText?.let { stringResource(R.string.unit_insulin_value, it) }
        ?: NO_VALUE_PLACEHOLDER
    val last24hValue = tiles.insulinLast24hText?.let { stringResource(R.string.unit_insulin_value, it) }
        ?: NO_VALUE_PLACEHOLDER
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.tileGap),
    ) {
        statTile(
            label = stringResource(R.string.home_tile_insulin),
            valueText = insulinValue,
            secondaryText = tiles.insulinAge?.let { ageText(it) },
            contentDescription = insulinTileDescription(tiles),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        statTile(
            label = stringResource(R.string.home_tile_insulin_24h),
            valueText = last24hValue,
            secondaryText = if (tiles.insulinLast24hText != null) {
                stringResource(R.string.home_tile_insulin_24h_secondary)
            } else {
                null
            },
            contentDescription = last24hTileDescription(tiles),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        extraTile?.let { tile ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                propagateMinConstraints = true,
            ) {
                tile()
            }
        }
    }
}

@Composable
private fun insulinTileDescription(tiles: HomeTilesUi): String {
    val doseText = tiles.insulinDoseText
    val age = tiles.insulinAge
    if (doseText == null || age == null) {
        return stringResource(R.string.home_tile_insulin_content_description_no_dose)
    }
    val units = spokenUnits(tiles.insulinDosePluralCount ?: 0, doseText)
    return stringResource(R.string.home_tile_insulin_content_description, units, spokenAge(age))
}

@Composable
private fun last24hTileDescription(tiles: HomeTilesUi): String {
    val totalText = tiles.insulinLast24hText
        ?: return stringResource(R.string.home_tile_insulin_24h_content_description_placeholder)
    val units = spokenUnits(tiles.insulinLast24hPluralCount ?: 0, totalText)
    return stringResource(R.string.home_tile_insulin_24h_content_description, units)
}

/** Level A stat tile reused by `:ui-full` tiles so both editions share the same anatomy. */
@Composable
fun statTile(
    label: String,
    valueText: String,
    secondaryText: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { this.contentDescription = contentDescription },
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space2),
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
