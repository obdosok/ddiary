package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun historyDayHeader(title: HistoryDayTitle, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val text = when (title) {
        HistoryDayTitle.Today -> stringResource(R.string.history_today)
        HistoryDayTitle.Yesterday -> stringResource(R.string.history_yesterday)
        is HistoryDayTitle.Date -> title.text
    }
    Text(
        text = text,
        style = typography.title,
        color = colors.glucoseValue,
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .padding(top = DdiaryDimensions.space4, bottom = DdiaryDimensions.space1),
    )
}
