package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryDimensions
import java.util.Locale

internal val GROUP_CORNER = 14.dp
private val GROUP_ROW_MIN_HEIGHT = 48.dp
private val HAIRLINE = 1.dp
private val CHIP_CORNER = 15.dp

/**
 * A rounded group on a light tint over the sheet with a small uppercase caption above it
 * (UI spec 0003 section 2a, D171); [trailing] sits at the end of the caption line.
 */
@Composable
internal fun formGroup(
    caption: String?,
    modifier: Modifier = Modifier,
    singleLineCaption: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        if (caption != null || trailing != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = DdiaryDimensions.space3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (caption != null) {
                    mealSectionLabel(
                        text = caption.uppercase(Locale.getDefault()),
                        isHeading = true,
                        singleLine = singleLineCaption,
                    )
                }
                trailing?.invoke()
            }
        }
        groupCard(content = content)
    }
}

/** The tinted card of a group. */
@Composable
internal fun groupCard(
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(color = color, shape = RoundedCornerShape(GROUP_CORNER), modifier = Modifier.fillMaxWidth()) {
        Column(content = content)
    }
}

/** The small uppercase caption of a [formGroup], for a control shown without a group card. */
@Composable
internal fun formCaption(text: String) {
    mealSectionLabel(
        text = text.uppercase(Locale.getDefault()),
        isHeading = true,
        modifier = Modifier.padding(horizontal = DdiaryDimensions.space3),
    )
}

/** One row of a [formGroup]: at least 48 dp high, clickable when [onClick] is given. */
@Composable
internal fun groupRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickable)
            .heightIn(min = GROUP_ROW_MIN_HEIGHT)
            .padding(horizontal = DdiaryDimensions.space3, vertical = DdiaryDimensions.space1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        content = content,
    )
}

/** A 1 dp hairline between two rows of a [formGroup], inset from the start. */
@Composable
internal fun groupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = DdiaryDimensions.space3),
        thickness = HAIRLINE,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/** A favourite or recent chip: tinted like a group, no outline (UI spec 0003 section 2a). */
@Composable
internal fun tintedChip(label: String, enabled: Boolean, description: String? = null, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        modifier = if (description == null) {
            Modifier
        } else {
            Modifier.semantics { contentDescription = description }
        },
        shape = RoundedCornerShape(CHIP_CORNER),
        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = null,
        label = { mealChipText(label) },
    )
}
