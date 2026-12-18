package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Consent to send a meal to [providerName] at [host] (UI spec 0005 section 9, spec 7.4); shown on the first AI
 * request and after the provider host changed. Reused by the meal AI flow (T04.32).
 */
@Composable
fun aiConsentDialog(
    providerName: String,
    host: String,
    onAgree: () -> Unit,
    onNotNow: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    AlertDialog(
        onDismissRequest = onNotNow,
        title = { Text(text = stringResource(R.string.ai_consent_title, providerName), style = typography.title) },
        text = { Text(text = stringResource(R.string.ai_consent_body, providerName, host)) },
        confirmButton = {
            TextButton(onClick = onAgree, modifier = buttonModifier) {
                Text(text = stringResource(R.string.ai_consent_agree), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onNotNow, modifier = buttonModifier) {
                Text(text = stringResource(R.string.ai_consent_not_now), style = typography.label)
            }
        },
    )
}
