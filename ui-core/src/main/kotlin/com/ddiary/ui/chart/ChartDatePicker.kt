package com.ddiary.ui.chart

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal fun chartLocalDateToUtcDateMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun chartIsDateSelectable(candidateDateMillis: Long, todayMillis: Long): Boolean =
    candidateDateMillis <= todayMillis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun chartDatePickerDialog(
    initialDate: LocalDate,
    today: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val todayMillis = remember(today) { chartLocalDateToUtcDateMillis(today) }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = remember(initialDate) { chartLocalDateToUtcDateMillis(initialDate) },
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    chartIsDateSelectable(utcTimeMillis, todayMillis)

                override fun isSelectableYear(year: Int): Boolean = year <= today.year
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { confirmChartDate(datePickerState.selectedDateMillis, todayMillis, onDateSelected) },
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.common_ok))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

private fun confirmChartDate(
    selectedDateMillis: Long?,
    todayMillis: Long,
    onDateSelected: (LocalDate) -> Unit,
) {
    if (selectedDateMillis == null) return
    if (!chartIsDateSelectable(selectedDateMillis, todayMillis)) return
    onDateSelected(Instant.ofEpochMilli(selectedDateMillis).atZone(ZoneOffset.UTC).toLocalDate())
}
