package com.ddiary.ui.screen.manualglucose

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
internal fun saveErrorBanner(visible: Boolean, messageRes: Int = R.string.manual_glucose_save_error) {
    if (visible) {
        val colors = DdiaryColors.from(MaterialTheme.colorScheme)
        val typography = DdiaryTypography.from(MaterialTheme.typography)
        Surface(color = colors.validationErrorContainer, shape = MaterialTheme.shapes.small) {
            Text(
                text = stringResource(messageRes),
                color = colors.validationErrorOnContainer,
                style = typography.body,
                modifier = Modifier
                    .padding(DdiaryDimensions.screenPadding)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
