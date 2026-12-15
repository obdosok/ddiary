package com.ddiary.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Insulin catalog screen: Bolus and Basal groups, Add button, custom rows open the edit form (UI spec 0005). */
@Composable
fun insulinCatalogScreen(
    state: InsulinCatalogUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onAddClick: () -> Unit = {},
    onEntryClick: (String) -> Unit = {},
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
                text = stringResource(R.string.settings_catalog),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.catalog_add), style = typography.label)
            }
            catalogGroup(headingRes = R.string.catalog_group_bolus, entries = state.bolus, onEntryClick = onEntryClick)
            catalogGroup(headingRes = R.string.catalog_group_basal, entries = state.basal, onEntryClick = onEntryClick)
        }
    }
}

@Composable
private fun catalogGroup(
    headingRes: Int,
    entries: List<InsulinCatalogEntry>,
    onEntryClick: (String) -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val separator = stringResource(R.string.catalog_timings_separator)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Text(
            text = stringResource(headingRes),
            style = typography.title,
            color = colors.glucoseValue,
            modifier = Modifier.semantics { heading() },
        )
        entries.forEach { entry ->
            val timings = listOfNotNull(entry.onset, entry.peak, entry.totalDuration).joinToString(separator)
            val rowModifier = if (entry.isBuiltIn) {
                Modifier
            } else {
                Modifier.clickable { onEntryClick(entry.id) }
            }
            Column(
                modifier = rowModifier
                    .fillMaxWidth()
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .semantics(mergeDescendants = true) {}
                    .padding(vertical = DdiaryDimensions.space2),
            ) {
                Text(text = entry.name, style = typography.body, color = colors.glucoseValue)
                if (timings.isNotEmpty()) {
                    Text(text = timings, style = typography.meta, color = colors.glucoseUnit)
                }
            }
        }
    }
}
