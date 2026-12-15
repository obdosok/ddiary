package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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

/** About screen: app name, version text, and the not-a-medical-device disclaimer (UI spec 0005). */
@Composable
fun aboutScreen(
    appName: String,
    versionText: String,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.screenBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(
                text = appName,
                style = typography.valueTile,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = versionText,
                style = typography.body,
                color = colors.glucoseUnit,
            )
            Text(
                text = stringResource(R.string.settings_about_disclaimer),
                style = typography.body,
                color = colors.glucoseValue,
            )
        }
    }
}
