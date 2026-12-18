package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.domain.meal.MealDraft
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

private const val AMOUNT_SEPARATOR = " × "

/** Favourite chips of an empty new meal form: a tap fills the form, then Save logs it (UI spec 0003 section 2). */
@Composable
internal fun mealQuickChips(favourites: List<Favourite>, enabled: Boolean, controller: MealFormController) {
    if (favourites.isEmpty()) return
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        mealSectionLabel(stringResource(R.string.meal_favourites_label), isHeading = true)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            favourites.forEach { favourite ->
                val label = favouriteChipLabel(favourite, formatter)
                tintedChip(label, enabled) { controller.onFavouriteTapped(favourite) }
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
