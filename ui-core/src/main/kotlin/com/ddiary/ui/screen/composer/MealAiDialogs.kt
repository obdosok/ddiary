package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.screen.settings.aiConsentDialog
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Opens the AI settings; the host provides it with the composer sheet, and it is absent where there is none. */
internal val LocalOpenAiSettings = staticCompositionLocalOf<(() -> Unit)?> { null }

/** The AI gate: "Set up AI" while not set up, the consent dialog while the provider host has no consent. */
@Composable
internal fun mealAiDialogs(gate: MealAiGate?, controller: MealFormController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    val openSettings = LocalOpenAiSettings.current
    when (gate) {
        null -> Unit
        is MealAiGate.Consent -> aiConsentDialog(
            providerName = gate.providerName,
            host = gate.host,
            onAgree = controller::onAiConsentAgreed,
            onNotNow = controller::onAiGateDismissed,
        )
        MealAiGate.SetUp -> AlertDialog(
            onDismissRequest = controller::onAiGateDismissed,
            title = { Text(text = stringResource(R.string.ai_setup_title), style = typography.title) },
            text = { Text(text = stringResource(R.string.ai_setup_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.onAiGateDismissed()
                        openSettings?.invoke()
                    },
                    modifier = buttonModifier,
                ) { Text(text = stringResource(R.string.ai_setup_open), style = typography.label) }
            },
            dismissButton = {
                TextButton(onClick = controller::onAiGateDismissed, modifier = buttonModifier) {
                    Text(text = stringResource(R.string.common_cancel), style = typography.label)
                }
            },
        )
    }
}

/** The error banner under the meal field; every form value stays and manual entry is still there. */
@Composable
internal fun aiErrorBanner(ai: MealAiState) {
    val error = ai.error ?: return
    val message = when (error) {
        MealAiFormError.OFFLINE -> stringResource(R.string.ai_error_offline, ai.providerName)
        MealAiFormError.KEY -> stringResource(R.string.ai_error_key, ai.providerName)
        MealAiFormError.MODEL -> stringResource(R.string.ai_error_model, ai.providerName, ai.model)
        MealAiFormError.LIMIT -> stringResource(R.string.ai_error_limit, ai.providerName)
        MealAiFormError.FAILED -> stringResource(R.string.ai_error_failed)
        MealAiFormError.PHOTO -> stringResource(R.string.ai_error_photo)
    }
    Text(
        text = message,
        style = DdiaryTypography.from(MaterialTheme.typography).meta,
        color = DdiaryColors.from(MaterialTheme.colorScheme).validationError,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** The first inline result: parse the field text with AI (UI spec 0003 section 9); absent without text or wiring. */
@Composable
internal fun aiParseRow(text: String, photoCount: Int, enabled: Boolean, controller: MealFormController) {
    if (text.isEmpty() || !controller.aiWired) return
    val hint = if (photoCount == 0) {
        stringResource(R.string.ai_parse_hint)
    } else {
        pluralStringResource(R.plurals.ai_parse_hint_photos, photoCount, photoCount)
    }
    suggestionRow(
        content = SuggestionRowContent(title = stringResource(R.string.ai_parse, text), subtitle = hint),
        enabled = enabled,
        onClick = controller::onParseWithAi,
    )
    groupDivider()
}

/** Photos attached with nothing typed, or AI not ready when they were taken: the way to parse them later. */
@Composable
internal fun aiParsePhotoRow(state: MealFormUiState, enabled: Boolean, controller: MealFormController) {
    if (!controller.aiWired || state.components.isNotEmpty() || state.search.query.isNotBlank()) return
    val count = state.photos.size
    suggestionRow(
        content = SuggestionRowContent(
            title = stringResource(R.string.ai_parse_photo),
            subtitle = pluralStringResource(R.plurals.ai_parse_photo_hint, count, count),
        ),
        enabled = enabled && state.canChangePhotos(),
        onClick = controller::onParseWithAi,
    )
}
