package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.domain.meal.MealDuration
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val ROW_HEIGHT = 52.dp
private const val SUMMARY_SEPARATOR = " · "
private const val SLIDER_MIN = 0.25f
private const val SLIDER_MAX = 3f
private const val SLIDER_STEPS = 10
private const val CARET_DOWN = "\u25BE"
private const val CARET_UP = "\u25B4"
private const val PORTION_MINUS = "\u2212"
private const val PORTION_PLUS = "+"

private val DURATION_CHOICES = listOf(
    MealChoice(MealDuration.AT_ONCE, R.string.meal_duration_at_once),
    MealChoice(MealDuration.ABOUT_15, R.string.meal_duration_15),
    MealChoice(MealDuration.ABOUT_30, R.string.meal_duration_30),
    MealChoice(MealDuration.OVER_45, R.string.meal_duration_45),
)

/** Collapsible "Meal details": portions of the whole meal and how long the meal took. */
@Composable
internal fun mealDetailsSection(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ROW_HEIGHT)
                .clickable(enabled = enabled, onClick = controller::onDetailsToggled)
                .padding(horizontal = DdiaryDimensions.space2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.meal_details), style = typography.label)
                Text(text = mealDetailsSummary(state, formatter), style = typography.meta)
            }
            Text(
                text = if (state.detailsExpanded) CARET_UP else CARET_DOWN,
                style = typography.label,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        if (state.detailsExpanded) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DdiaryDimensions.space3),
                    verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
                ) {
                    portionsControl(state.portionFactor, controller, enabled, formatter)
                    mealCompactChoiceRow(
                        labelRes = R.string.meal_duration_label,
                        choices = DURATION_CHOICES,
                        selected = state.duration,
                        enabled = enabled,
                        onSelected = controller::onDurationSelected,
                    )
                    Text(text = stringResource(R.string.meal_texture_note), style = typography.meta)
                }
            }
        }
    }
}

@Composable
private fun mealDetailsSummary(state: MealFormUiState, formatter: MealNumberFormatter): String {
    val textured = state.components.count { it.texture != null }
    val parts = listOfNotNull(
        if (state.portionFactor != 1.0) {
            stringResource(R.string.meal_details_portions, formatter.formatCount(state.portionFactor))
        } else {
            null
        },
        state.duration?.let { duration ->
            if (duration == MealDuration.AT_ONCE) {
                stringResource(R.string.meal_details_duration_at_once)
            } else {
                stringResource(R.string.meal_details_duration, stringResource(durationLabelRes(duration)))
            }
        },
        if (textured > 0) {
            stringResource(R.string.meal_details_texture, textured.toString(), state.components.size.toString())
        } else {
            null
        },
    )
    return if (parts.isEmpty()) {
        stringResource(R.string.meal_details_empty)
    } else {
        parts.joinToString(SUMMARY_SEPARATOR)
    }
}

private fun durationLabelRes(duration: MealDuration): Int =
    DURATION_CHOICES.first { it.value == duration }.labelRes

@Composable
private fun portionsControl(
    factor: Double,
    controller: MealFormController,
    enabled: Boolean,
    formatter: MealNumberFormatter,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val description = stringResource(R.string.meal_portions_description)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Text(text = stringResource(R.string.meal_portions_label), style = typography.meta)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            stepperButton(
                symbol = PORTION_MINUS,
                description = stringResource(R.string.meal_portions_less),
                enabled = enabled,
                typography = typography,
                onClick = controller::onPortionFactorDecremented,
            )
            Text(
                text = stringResource(R.string.meal_portions_value, formatter.formatCount(factor)),
                style = typography.label,
            )
            stepperButton(
                symbol = PORTION_PLUS,
                description = stringResource(R.string.meal_portions_more),
                enabled = enabled,
                typography = typography,
                onClick = controller::onPortionFactorIncremented,
            )
            // The weight gives the track the remaining width; the explicit colours keep it visible on the card.
            Slider(
                value = factor.toFloat().coerceIn(SLIDER_MIN, SLIDER_MAX),
                onValueChange = { controller.onPortionFactorChanged(it.toDouble()) },
                valueRange = SLIDER_MIN..SLIDER_MAX,
                steps = SLIDER_STEPS,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
                    activeTickColor = MaterialTheme.colorScheme.onPrimary,
                    inactiveTickColor = MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = description },
            )
        }
    }
}
