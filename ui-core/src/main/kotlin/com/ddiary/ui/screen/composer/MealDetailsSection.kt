package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.domain.meal.MealDuration
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val ROW_HEIGHT = 52.dp
private const val SUMMARY_SEPARATOR = " · "
private const val SLIDER_MIN = 0.25f
private const val SLIDER_MAX = 3f
private const val SLIDER_STEPS = 10
private const val CHEVRON_COLLAPSED = "\u203A"
private const val CHEVRON_EXPANDED = "\u2304"
private const val PORTION_MINUS = "\u2212"
private const val PORTION_PLUS = "+"

private val DURATION_CHOICES = listOf(
    MealChoice(MealDuration.AT_ONCE, R.string.meal_duration_at_once),
    MealChoice(MealDuration.ABOUT_15, R.string.meal_duration_15),
    MealChoice(MealDuration.ABOUT_30, R.string.meal_duration_30),
    MealChoice(MealDuration.OVER_45, R.string.meal_duration_45),
)

/** The "Meal details" group: one row with the summary; a tap expands portions and duration in the same group. */
@Composable
internal fun mealDetailsSection(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val formatter = rememberMealFormatter()
    formGroup(caption = null) {
        groupRow(
            modifier = Modifier.heightIn(min = ROW_HEIGHT),
            onClick = if (enabled) controller::onDetailsToggled else null,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.meal_details), style = typography.body)
                Text(text = mealDetailsSummary(state, formatter), style = typography.meta, color = colors.glucoseUnit)
            }
            Text(
                text = if (state.detailsExpanded) CHEVRON_EXPANDED else CHEVRON_COLLAPSED,
                style = typography.label,
                color = colors.glucoseUnit,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        if (state.detailsExpanded) {
            groupDivider()
            Column(
                modifier = Modifier.fillMaxWidth().padding(DdiaryDimensions.space3),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                nameField(state, controller, enabled)
                portionsControl(state.portionFactor, controller, enabled, formatter)
                durationControl(state.duration, controller, enabled)
                mealSectionLabel(stringResource(R.string.meal_texture_note))
            }
        }
    }
}

@Composable
private fun nameField(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        mealSectionLabel(stringResource(R.string.meal_name_caption))
        mealCompactField(
            value = state.description,
            onValueChange = controller::onDescriptionChanged,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            config = MealFieldConfig(placeholder = state.mealText().ifEmpty { null }, maxLines = 3),
        )
    }
}

@Composable
private fun durationControl(selected: MealDuration?, controller: MealFormController, enabled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        mealSectionLabel(stringResource(R.string.meal_duration_label))
        segmentedControl(
            labels = DURATION_CHOICES.map { stringResource(it.labelRes) },
            selectedIndex = DURATION_CHOICES.indexOfFirst { it.value == selected }.takeIf { it >= 0 },
            onSelected = { controller.onDurationSelected(DURATION_CHOICES[it].value) },
            modifier = Modifier.fillMaxWidth(),
            isEnabled = { enabled },
        )
    }
}

@Composable
private fun mealDetailsSummary(state: MealFormUiState, formatter: MealNumberFormatter): String {
    val textured = state.components.count { it.texture != null }
    val withSugars = state.components.count { it.sugarsShareOrNull() != null }
    val parts = listOfNotNull(
        state.mealText().trim().takeIf { it.isNotEmpty() }?.let { stringResource(R.string.meal_details_name, it) },
        stringResource(R.string.meal_details_portion, formatter.formatCount(state.portionFactor)),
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
        if (withSugars > 0) {
            stringResource(R.string.meal_details_sugars, withSugars.toString(), state.components.size.toString())
        } else {
            null
        },
    )
    return parts.joinToString(SUMMARY_SEPARATOR)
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
        mealSectionLabel(stringResource(R.string.meal_portions_label))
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
