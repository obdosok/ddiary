package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.InjectionSiteOption
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTypography

/** Insulins Settings section: Catalog and Injection sites rows with visible summaries (UI spec 0005). */
@Composable
fun insulinsSection(
    catalogNames: List<String>,
    onCatalogClick: () -> Unit,
    siteOptions: List<InjectionSiteOption> = emptyList(),
    onSitesClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(modifier = modifier.fillMaxWidth()) {
        settingRow(label = stringResource(R.string.settings_catalog), onClick = onCatalogClick) {
            Text(
                text = catalogSummary(catalogNames),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        }
        settingRow(label = stringResource(R.string.settings_sites), onClick = onSitesClick) {
            Text(
                text = sitesSummary(siteOptions),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        }
    }
}

@Composable
private fun sitesSummary(options: List<InjectionSiteOption>): String {
    val separator = stringResource(R.string.settings_sites_summary_separator)
    val labels = options.map { injectionSiteLabel(it) }
    return labels.joinToString(separator)
}

@Composable
private fun catalogSummary(names: List<String>): String = when {
    names.isEmpty() -> ""
    names.size == 1 -> names[0]
    names.size == 2 -> stringResource(R.string.settings_catalog_summary_two, names[0], names[1])
    else -> stringResource(R.string.settings_catalog_summary_more, names[0], names[1], names.size - 2)
}
