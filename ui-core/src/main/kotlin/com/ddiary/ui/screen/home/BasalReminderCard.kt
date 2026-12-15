package com.ddiary.ui.screen.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Pinned basal reminder card on Home: the user's scheduled basal and one Add action that opens the
 * prefilled Insulin form (docs/specs/ui/0005-settings-and-basal-reminder.md).
 */
@Composable
internal fun basalReminderCard(
    reminder: BasalReminderUi,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val addActionLabel = stringResource(R.string.basal_card_add_content_description)
    val description = basalCardDescription(reminder)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = description
                customActions = listOf(
                    CustomAccessibilityAction(label = addActionLabel) {
                        onAddClick()
                        true
                    },
                )
            },
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, DdiaryTheme.dataColors.dataInsulin),
    ) {
        Row(
            modifier = Modifier.padding(DdiaryDimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            ) {
                Text(
                    text = reminder.titleText,
                    style = typography.title,
                    color = colors.glucoseValue,
                )
                Text(
                    text = reminder.lineText,
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .widthIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.basal_card_add),
                    style = typography.label,
                )
            }
        }
    }
}

@Composable
private fun basalCardDescription(reminder: BasalReminderUi): String {
    val spokenUnitsText = spokenUnits(reminder.dosePluralCount, reminder.doseText)
    val spokenAgeText = spokenDuration(reminder.age)
    val template = if (reminder.isOverdue) {
        R.string.basal_card_content_description_overdue
    } else {
        R.string.basal_card_content_description_due_in
    }
    return stringResource(
        template,
        reminder.titleText,
        reminder.insulinName,
        spokenUnitsText,
        spokenAgeText,
    )
}
