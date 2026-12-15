package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val BUILT_IN_SITES = listOf(InjectionSite.ABDOMEN, InjectionSite.THIGH, InjectionSite.ARM)

/** Optional injection site and its side; the side row exists only with a site (UI spec 0002). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun injectionSiteSection(
    state: InsulinFormUiState,
    onSiteSelected: (InjectionSite?) -> Unit,
    onSideClicked: (InjectionSide) -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(text = stringResource(R.string.insulin_site_label), style = typography.label)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            BUILT_IN_SITES.forEach { site ->
                FilterChip(
                    selected = state.site == site,
                    onClick = { onSiteSelected(site) },
                    enabled = !state.isSaving,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(site.labelRes), style = typography.label) },
                )
            }
            FilterChip(
                selected = state.site == null,
                onClick = { onSiteSelected(null) },
                enabled = !state.isSaving,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = stringResource(R.string.insulin_site_not_set), style = typography.label) },
            )
            state.customSites.forEach { option ->
                FilterChip(
                    selected = state.site == option.site,
                    onClick = { onSiteSelected(option.site) },
                    enabled = !state.isSaving,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = option.name.orEmpty(), style = typography.label) },
                )
            }
        }
        if (state.site != null) {
            Text(text = stringResource(R.string.insulin_side_label), style = typography.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                InjectionSide.entries.forEach { side ->
                    FilterChip(
                        selected = state.side == side,
                        onClick = { onSideClicked(side) },
                        enabled = !state.isSaving,
                        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                        label = { Text(text = stringResource(side.labelRes), style = typography.label) },
                    )
                }
            }
        }
    }
}

private val InjectionSite.labelRes: Int
    get() = when (this) {
        InjectionSite.ABDOMEN -> R.string.insulin_site_abdomen
        InjectionSite.THIGH -> R.string.insulin_site_thigh
        InjectionSite.ARM -> R.string.insulin_site_arm
        else -> R.string.insulin_site_label
    }

private val InjectionSide.labelRes: Int
    get() = when (this) {
        InjectionSide.LEFT -> R.string.insulin_side_left
        InjectionSide.RIGHT -> R.string.insulin_side_right
    }
