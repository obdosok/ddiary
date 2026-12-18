package com.ddiary.ui.screen.composer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import com.ddiary.diary.MealReading
import com.ddiary.diary.chipName
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Recent meals of an empty new form: one scrolling row; a tap repeats that meal into the form (UI spec 0003). */
@Composable
internal fun mealRecentChips(recent: List<MealReading>, enabled: Boolean, controller: MealFormController) {
    if (recent.isEmpty()) return
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(
            text = stringResource(R.string.meal_recent_label),
            style = typography.label,
            modifier = Modifier.semantics { heading() },
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            recent.forEach { reading ->
                val carbs = reading.meal.carbsGrams?.let(formatter::formatWhole)
                val label = if (carbs == null) {
                    reading.chipName()
                } else {
                    stringResource(R.string.meal_recent_chip, reading.chipName(), carbs)
                }
                AssistChip(
                    onClick = { controller.onRecentTapped(reading) },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = {
                        Text(text = label, style = typography.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                )
            }
        }
    }
}
