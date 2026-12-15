package com.ddiary.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.diary.InjectionSiteOption
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Injection sites screen: built-ins, custom sites, Add site, and the NFC default picker (UI spec 0005). */
@Composable
fun injectionSitesScreen(
    state: InjectionSitesUiState,
    actions: InjectionSitesActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(modifier = modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
        ) {
            Text(
                text = stringResource(R.string.settings_sites),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            Button(
                onClick = actions.onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.sites_add), style = typography.label)
            }
            if (state.saveError) settingsSaveErrorBanner()
            Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
                state.sites.forEach { option -> siteRow(option, actions.onSiteClick) }
            }
            settingRow(
                label = stringResource(R.string.sites_nfc_default),
                onClick = actions.onDefaultRowClick,
            ) {
                Text(
                    text = if (state.defaultSite == null) {
                        stringResource(R.string.sites_nfc_default_not_set)
                    } else {
                        injectionSiteLabel(state.defaultSite, state.sites)
                    },
                    style = typography.body,
                    color = colors.glucoseUnit,
                )
            }
        }
    }
    if (state.defaultPickerVisible) {
        defaultSitePicker(
            state = state,
            onSelected = actions.onDefaultSelected,
            onDismiss = actions.onDefaultDismiss,
        )
    }
}

@Composable
private fun siteRow(option: InjectionSiteOption, onSiteClick: (String) -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val clickModifier = if (option.isBuiltIn) {
        Modifier
    } else {
        Modifier.clickable { onSiteClick(option.site.value) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .then(clickModifier)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = injectionSiteLabel(option), style = typography.body, color = colors.glucoseValue)
    }
}

@Composable
private fun defaultSitePicker(
    state: InjectionSitesUiState,
    onSelected: (InjectionSite?) -> Unit,
    onDismiss: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.sites_nfc_default), style = typography.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            ) {
                pickerRow(
                    label = stringResource(R.string.sites_nfc_default_not_set),
                    selected = state.defaultSite == null,
                    onClick = { onSelected(null) },
                )
                state.sites.forEach { option ->
                    pickerRow(
                        label = injectionSiteLabel(option),
                        selected = state.defaultSite == option.site,
                        onClick = { onSelected(option.site) },
                    )
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun pickerRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text = label, style = typography.body)
    }
}
