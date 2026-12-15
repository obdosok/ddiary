package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Settings list per UI spec 0005: General (units), save-error banner, and the hoisted route. */
@Composable
fun settingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    route: SettingsRoute,
    onRouteChange: (SettingsRoute) -> Unit,
    contentPadding: PaddingValues,
) {
    val routedActions = actions.copy(onRouteChange = onRouteChange)
    when (route) {
        SettingsRoute.LIST -> {
            val colors = DdiaryColors.from(MaterialTheme.colorScheme)
            val typography = DdiaryTypography.from(MaterialTheme.typography)
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = colors.screenBackground,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(DdiaryDimensions.screenPadding),
                    verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = typography.title,
                        color = colors.glucoseValue,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (state.saveError) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.validationErrorContainer,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_save_error),
                                style = typography.body,
                                color = colors.validationErrorOnContainer,
                                modifier = Modifier
                                    .padding(DdiaryDimensions.screenPadding)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
                        Text(
                            text = stringResource(R.string.settings_section_general),
                            style = typography.title,
                            color = colors.glucoseValue,
                            modifier = Modifier.semantics { heading() },
                        )
                        generalSection(
                            displayUnit = state.displayUnit,
                            onDisplayUnitSelected = routedActions.onDisplayUnitSelected,
                        )
                    }
                }
            }
        }
    }
}
