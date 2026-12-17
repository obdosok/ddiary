package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.domain.meal.MealDraft
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val AMOUNT_SEPARATOR = " × "

/** Favourite chips of an empty new meal form: a tap fills the form, then Save logs it (UI spec 0003 section 2). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun mealQuickChips(favourites: List<Favourite>, enabled: Boolean, controller: MealFormController) {
    if (favourites.isEmpty()) return
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(
            text = stringResource(R.string.meal_favourites_label),
            style = typography.label,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            favourites.forEach { favourite ->
                AssistChip(
                    onClick = { controller.onFavouriteTapped(favourite) },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = {
                        Text(text = favouriteChipLabel(favourite, formatter), style = typography.label)
                    },
                )
            }
        }
    }
}

@Composable
private fun favouriteChipLabel(favourite: Favourite, formatter: MealNumberFormatter): String {
    // Carbs of the whole favourite, including its portion factor, from the domain total (no own math).
    val carbs = MealDraft(
        name = null,
        components = favourite.components,
        portionFactor = favourite.portionFactor,
    ).totalMacros.carbsGrams
    val carbsText = formatter.formatWhole(carbs)
    return when (favourite.kind) {
        FavouriteKind.COMPONENT -> {
            val component = favourite.components.first()
            val amount = formatter.formatCount(component.unitCount) + AMOUNT_SEPARATOR +
                naturalUnitLabel(component.naturalUnit)
            stringResource(R.string.meal_favourite_component_chip, favourite.name, amount, carbsText)
        }
        FavouriteKind.MEAL -> stringResource(R.string.meal_favourite_meal_chip, favourite.name, carbsText)
    }
}
