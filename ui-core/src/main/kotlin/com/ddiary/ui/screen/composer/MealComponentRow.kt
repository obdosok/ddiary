package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val ROW_HEIGHT = 52.dp
private const val AMOUNT_SEPARATOR = " × "
private const val META_SEPARATOR = " · "

/** Collapsed one-line meal component row (UI spec 0003 section 2). */
@Composable
internal fun mealComponentRow(
    draft: MealComponentDraft,
    carbsGrams: Double?,
    enabled: Boolean,
    onExpand: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val meta = mealRowMeta(draft, formatter)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clickable(enabled = enabled, onClick = onExpand)
            .padding(horizontal = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = draft.nameText,
                style = typography.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = typography.meta,
                color = colors.glucoseUnit,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        carbsGrams?.let { carbs ->
            Text(
                text = stringResource(R.string.meal_component_carbs, formatter.formatWhole(carbs)),
                style = typography.label,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun mealRowMeta(draft: MealComponentDraft, formatter: MealNumberFormatter): String {
    val grams = draft.gramsPerUnit?.takeIf { draft.showsGrams() && it.isFinite() && it > 0.0 }
    val amount = draft.countText + AMOUNT_SEPARATOR + naturalUnitLabel(draft.unit) +
        (grams?.let { " " + stringResource(R.string.meal_row_grams, formatter.formatCount(it)) }.orEmpty())
    return (listOf(amount) + listOfNotNull(draft.texture?.let { mealTextureLabel(it) }) + mealBadgeParts(draft))
        .joinToString(META_SEPARATOR)
}
