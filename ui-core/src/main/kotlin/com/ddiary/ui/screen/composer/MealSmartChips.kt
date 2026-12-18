package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.MealReading
import com.ddiary.diary.QuickMeal
import com.ddiary.diary.chipName
import com.ddiary.domain.EventTime
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import java.text.BreakIterator
import java.util.Locale

private const val FAVOURITE_MARK = "★ "
private const val CHIP_NAME_MAX_GRAPHEMES = 22
private const val ELLIPSIS = "…"
private const val DAYS_PER_WEEK = 7L
private const val SECONDS_PER_HOUR = 3_600
private const val SECONDS_PER_MINUTE = 60

/**
 * The idle form's two blocks under the search field (UI spec 0003 section 2a): "Usually at this time" chips and,
 * on a form without components, the "Recent · repeat" rows. A tap on either is a ready meal; the time never changes.
 */
@Composable
internal fun mealSmartChips(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val showRecent = state.components.isEmpty() && state.recent.isNotEmpty()
    if (state.quick.isEmpty() && !showRecent) return
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
        if (state.quick.isNotEmpty()) quickChips(state.quick, controller, enabled)
        if (showRecent) recentRows(state.recent, controller, enabled)
    }
}

@Composable
private fun quickChips(quick: List<QuickMeal>, controller: MealFormController, enabled: Boolean) {
    val formatter = rememberMealFormatter()
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        mealSectionLabel(
            text = stringResource(R.string.meal_quick_label).uppercase(Locale.getDefault()),
            isHeading = true,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
            items(quick) { meal ->
                val carbs = meal.carbsGrams?.let(formatter::formatWhole)
                val name = if (meal.isFavourite) FAVOURITE_MARK + meal.name else meal.name
                val shortName = truncateGraphemes(name, CHIP_NAME_MAX_GRAPHEMES)
                val label = if (carbs == null) shortName else stringResource(R.string.meal_quick_chip, shortName, carbs)
                val description = if (carbs == null) name else stringResource(R.string.meal_quick_chip, name, carbs)
                tintedChip(label, enabled, description = description) { controller.onQuickMealPicked(meal) }
            }
        }
    }
}

/** At most [maxGraphemes] user-perceived characters, then an ellipsis; a surrogate pair or accent is never split. */
internal fun truncateGraphemes(text: String, maxGraphemes: Int): String {
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(text)
    var count = 0
    var kept = 0
    var boundary = iterator.next()
    while (boundary != BreakIterator.DONE) {
        count += 1
        if (count > maxGraphemes) return text.substring(0, kept) + ELLIPSIS
        kept = boundary
        boundary = iterator.next()
    }
    return text
}

@Composable
private fun recentRows(recent: List<MealReading>, controller: MealFormController, enabled: Boolean) {
    val formatter = rememberMealFormatter()
    val now = controller.nowEventTime()
    formGroup(caption = stringResource(R.string.meal_recent_label)) {
        recent.forEachIndexed { index, reading ->
            if (index > 0) groupDivider()
            suggestionRow(
                content = SuggestionRowContent(
                    title = reading.chipName(),
                    subtitle = relativeTime(reading.eventTime, now),
                    trailing = reading.meal.carbsGrams?.let {
                        stringResource(R.string.meal_recent_carbs, formatter.formatWhole(it))
                    },
                ),
                enabled = enabled,
                onClick = { controller.onRecentPicked(reading) },
            )
        }
    }
}

/** "today, 08:10", "yesterday, 08:10", then whole days, then whole weeks ago; local days by each time's own offset. */
@Composable
private fun relativeTime(time: EventTime, now: EventTime): String {
    val resources = LocalContext.current.resources
    val days = now.localEpochDay - time.localEpochDay
    val clock = String.format(
        Locale.ROOT,
        "%02d:%02d",
        time.localSecondOfDay / SECONDS_PER_HOUR,
        time.localSecondOfDay % SECONDS_PER_HOUR / SECONDS_PER_MINUTE,
    )
    return when {
        days <= 0L -> stringResource(R.string.meal_recent_today, clock)
        days == 1L -> stringResource(R.string.meal_recent_yesterday, clock)
        days < 2 * DAYS_PER_WEEK -> resources.getQuantityString(R.plurals.meal_recent_days_ago, days.toInt(), days)
        else -> {
            val weeks = days / DAYS_PER_WEEK
            resources.getQuantityString(R.plurals.meal_recent_weeks_ago, weeks.toInt(), weeks)
        }
    }
}

internal fun MealFormController.nowEventTime(): EventTime =
    EventTime(environment.time.nowUtcEpochMs(), environment.time.currentUtcOffsetSeconds())
