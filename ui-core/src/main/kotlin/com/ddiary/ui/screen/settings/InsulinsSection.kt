package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.BasalSchedule
import com.ddiary.ui.R
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTypography
import java.time.LocalTime

private const val MINUTES_PER_HOUR = 60

/** Insulins Settings section: the Catalog row and the Basal schedule row with their summaries (UI spec 0005). */
@Composable
fun insulinsSection(
    catalogNames: List<String>,
    basalSchedule: BasalSchedule?,
    onCatalogClick: () -> Unit,
    onBasalScheduleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { InsulinDoseFormatter(locale) }
    Column(modifier = modifier.fillMaxWidth()) {
        settingRow(label = stringResource(R.string.settings_catalog), onClick = onCatalogClick) {
            Text(
                text = catalogSummary(catalogNames),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        }
        settingRow(label = stringResource(R.string.settings_basal_schedule), onClick = onBasalScheduleClick) {
            Text(
                text = basalScheduleSummary(basalSchedule, formatter),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        }
    }
}

@Composable
private fun catalogSummary(names: List<String>): String = when {
    names.isEmpty() -> ""
    names.size == 1 -> names[0]
    names.size == 2 -> stringResource(R.string.settings_catalog_summary_two, names[0], names[1])
    else -> stringResource(R.string.settings_catalog_summary_more, names[0], names[1], names.size - 2)
}

@Composable
private fun basalScheduleSummary(schedule: BasalSchedule?, formatter: InsulinDoseFormatter): String {
    if (schedule == null) return stringResource(R.string.settings_basal_off)
    val doses = schedule.doses
    val times = doses.map { dose -> formatter.formatTimeOfDay(dose.localMinuteOfDay.toLocalTime()) }
    return if (doses.size == 1) {
        val doseText = stringResource(R.string.unit_insulin_value, formatter.formatDose(doses[0].standardDose))
        stringResource(R.string.settings_basal_summary_once, times[0], doseText)
    } else {
        stringResource(R.string.settings_basal_summary_twice, times[0], times[1])
    }
}

private fun Int.toLocalTime(): LocalTime = LocalTime.of(this / MINUTES_PER_HOUR, this % MINUTES_PER_HOUR)
