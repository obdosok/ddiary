package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.screen.settings.BackgroundRow
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Home setup card (UI spec 0015 section 4): the rows still missing and its two actions. */
data class BackgroundSetupCard(
    val rows: List<BackgroundRow>,
    val onSetUp: () -> Unit,
    val onNotNow: () -> Unit,
)

@Composable
internal fun backgroundSetupCard(card: BackgroundSetupCard, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    homeCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space3),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Text(
                text = stringResource(R.string.background_setup_title),
                style = typography.body,
                color = colors.glucoseValue,
            )
            card.rows.forEach { row ->
                Text(text = stringResource(row.labelRes()), style = typography.meta, color = colors.glucoseUnit)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = card.onNotNow,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) {
                    Text(text = stringResource(R.string.background_setup_later), style = typography.label)
                }
                Button(
                    onClick = card.onSetUp,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) {
                    Text(text = stringResource(R.string.background_setup_action), style = typography.label)
                }
            }
        }
    }
}

private fun BackgroundRow.labelRes(): Int = when (this) {
    BackgroundRow.NOTIFICATIONS -> R.string.background_notifications
    BackgroundRow.EXACT_TIMING -> R.string.background_exact_timing
    BackgroundRow.BATTERY -> R.string.background_battery
}
