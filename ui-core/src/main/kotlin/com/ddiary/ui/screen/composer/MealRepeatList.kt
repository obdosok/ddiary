package com.ddiary.ui.screen.composer

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.QuickMealReason
import com.ddiary.domain.EventTime
import com.ddiary.ui.R
import java.util.Locale

private const val FAVOURITE_MARK = "★ "
private const val MAX_ROWS_UNDER_ADDED = 3
private const val DAYS_PER_WEEK = 7L
private const val SECONDS_PER_HOUR = 3_600
private const val SECONDS_PER_MINUTE = 60

/**
 * The idle form's one "Repeat" list (UI spec 0003 section 2a): the same rows as the search results with a reason
 * under each name. A tap is a ready meal; the time never changes. Under the Added group it gives way to "Usually
 * together with" and shows at most three rows. The editor shows only the latter.
 */
@Composable
internal fun mealRepeatList(
    state: MealFormUiState,
    controller: MealFormController,
    enabled: Boolean,
    editing: Boolean,
) {
    val together = state.components.isNotEmpty() && mealTogetherList(state, controller, enabled)
    if (together || editing) return
    val underAdded = state.components.isNotEmpty() || state.photos.isNotEmpty()
    val rows = if (underAdded) state.quick.take(MAX_ROWS_UNDER_ADDED) else state.quick
    if (rows.isEmpty()) return
    val formatter = rememberMealFormatter()
    val now = controller.nowEventTime()
    formGroup(caption = stringResource(R.string.meal_repeat_label)) {
        rows.forEachIndexed { index, meal ->
            if (index > 0) groupDivider()
            val eventTime = meal.eventTime
            suggestionRow(
                content = SuggestionRowContent(
                    title = if (meal.reason == QuickMealReason.FAVOURITE) FAVOURITE_MARK + meal.name else meal.name,
                    subtitle = when (meal.reason) {
                        QuickMealReason.FAVOURITE -> stringResource(R.string.meal_repeat_favourite)
                        QuickMealReason.USUAL_TIME -> LocalContext.current.resources
                            .getQuantityString(R.plurals.meal_repeat_usual, meal.usualCount, meal.usualCount)
                        QuickMealReason.RECENT -> eventTime?.let { relativeTime(it, now) }
                    },
                    trailing = meal.carbsGrams?.let {
                        stringResource(R.string.meal_recent_carbs, formatter.formatWhole(it))
                    },
                ),
                enabled = enabled,
                onClick = { controller.onQuickMealPicked(meal) },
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
