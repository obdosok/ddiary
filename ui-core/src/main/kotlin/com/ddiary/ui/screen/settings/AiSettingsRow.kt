package com.ddiary.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.ddiary.diary.AiProvider
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The Settings list row of the AI screen: "provider · key saved", or "Not set up" (UI spec 0005 section 9). */
@Composable
internal fun aiSettingsRow(summary: AiRowSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val summaryText = aiSummaryText(summary)
    val rowLabel = stringResource(R.string.settings_ai)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = rowLabel
                stateDescription = summaryText
            }
            .padding(vertical = DdiaryDimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = summaryText, style = typography.body, color = colors.glucoseValue)
    }
}

/** "provider · key saved", or "Not set up". */
@Composable
internal fun aiSummaryText(summary: AiRowSummary): String = when (summary.provider) {
    null -> stringResource(R.string.settings_ai_not_set_up)
    else -> stringResource(R.string.settings_ai_summary, aiProviderLabel(summary.provider))
}

/** The provider shown in rows and chips; [AiProvider.CUSTOM] is the localized "Custom". */
@Composable
internal fun aiProviderLabel(provider: AiProvider): String =
    provider.label ?: stringResource(R.string.ai_settings_custom)

/** What the Settings list shows of the AI setup: the provider once set up with a saved key, else null. */
data class AiRowSummary(val provider: AiProvider? = null)
