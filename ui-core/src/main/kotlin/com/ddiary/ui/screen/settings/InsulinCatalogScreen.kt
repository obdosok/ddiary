package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Insulin catalog screen: Bolus and Basal groups in catalog order, hidden rows omitted (UI spec 0005). */
@Composable
fun insulinCatalogScreen(
    state: InsulinCatalogUiState,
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
                text = stringResource(R.string.settings_catalog),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            catalogGroup(headingRes = R.string.catalog_group_bolus, entries = state.bolus)
            catalogGroup(headingRes = R.string.catalog_group_basal, entries = state.basal)
        }
    }
}

@Composable
private fun catalogGroup(headingRes: Int, entries: List<InsulinCatalogEntry>) {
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
            Column(
                modifier = Modifier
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
