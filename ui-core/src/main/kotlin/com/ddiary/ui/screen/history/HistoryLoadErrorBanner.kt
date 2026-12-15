package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun historyLoadErrorBanner(onRetryLoad: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.validationErrorContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(DdiaryDimensions.screenPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(
                text = stringResource(R.string.history_load_error),
                style = typography.body,
                color = colors.validationErrorOnContainer,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(
                onClick = onRetryLoad,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.common_retry),
                    style = typography.label,
                    color = colors.validationErrorOnContainer,
                )
            }
        }
    }
}
