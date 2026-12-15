package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.component.outOfRangeMarker
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Reading header: latest manual glucose reading with its age; no stale or no-data styling before
 * EP03 (docs/specs/ui/0013-home-and-app-shell.md section 2).
 */
@Composable
internal fun glucoseHeader(
    reading: HomeHeaderReading?,
    showNoReading: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        if (reading == null) {
            Text(
                text = NO_VALUE_PLACEHOLDER,
                style = typography.valueHero,
                color = colors.glucoseValue,
            )
            if (showNoReading) {
                Text(
                    text = stringResource(R.string.home_header_no_reading),
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
        } else {
            Row {
                Text(
                    text = reading.valueText,
                    style = typography.valueHero,
                    color = colors.glucoseValue,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    text = reading.unitText,
                    style = typography.meta,
                    color = colors.glucoseUnit,
                    modifier = Modifier
                        .alignByBaseline()
                        .padding(start = DdiaryDimensions.space1),
                )
            }
            Text(
                text = stringResource(R.string.home_header_source_fingerstick, ageText(reading.age)),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
            if (reading.isOutOfRange) {
                outOfRangeMarker()
            }
        }
    }
}

private const val NO_VALUE_PLACEHOLDER = "\u2014"
