package com.ddiary.ui.full.settings

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.full.R

/** The "Glucose alerts" Settings row below "Target range", showing "low: on · high: off" (UI spec 0017 section 1). */
@Composable
fun glucoseAlertsRow(lowEnabled: Boolean, highEnabled: Boolean, onClick: () -> Unit) {
    val on = stringResource(R.string.alert_settings_summary_on)
    val off = stringResource(R.string.alert_settings_summary_off)
    alertLabelValueRow(
        label = stringResource(R.string.alert_settings_title),
        value = stringResource(
            R.string.alert_settings_summary,
            if (lowEnabled) on else off,
            if (highEnabled) on else off,
        ),
        modifier = Modifier
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {},
    )
}
