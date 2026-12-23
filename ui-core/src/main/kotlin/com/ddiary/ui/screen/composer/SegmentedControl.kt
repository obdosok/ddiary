package com.ddiary.ui.screen.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryDimensions

// With fitted segments a long label gets more width, and this base keeps a short one at the 48 dp touch target.
private const val FIT_BASE = 6f
private val TRACK_CORNER = 12.dp
private val SEGMENT_CORNER = 10.dp
private val TRACK_PADDING = 2.dp
private const val DISABLED_ALPHA = 0.38f

/**
 * How [segmentedControl] shows its parts: [fitLabels] gives a longer label more width, [descriptions] replace the
 * labels for a screen reader, [narrowParts] pads them less where the control shares its line, and [boldSelected]
 * marks the choice by weight too, where the fill alone is only colour.
 */
internal data class SegmentedOptions(
    val fitLabels: Boolean = false,
    val descriptions: List<String>? = null,
    val boldSelected: Boolean = false,
    val narrowParts: Boolean = false,
)

/**
 * A single-choice control as a tinted track: the selected segment is filled with `secondaryContainer`, with no
 * outline and no check icon (UI spec 0003 section 2a). A tap on the selected segment is reported too, so a caller
 * may clear the choice. [selectedIndex] null means none.
 */
@Composable
internal fun segmentedControl(
    labels: List<String>,
    selectedIndex: Int?,
    onSelected: (Int) -> Unit,
    isEnabled: (Int) -> Boolean = { true },
    options: SegmentedOptions = SegmentedOptions(),
) {
    val scheme = MaterialTheme.colorScheme
    val descriptions = options.descriptions
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TRACK_CORNER))
            .background(scheme.surfaceContainerHigh)
            .padding(TRACK_PADDING)
            .selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val enabled = isEnabled(index)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(if (options.fitLabels) label.length + FIT_BASE else 1f)
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .clip(RoundedCornerShape(SEGMENT_CORNER))
                    .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh)
                    .then(
                        descriptions?.get(index)?.let { Modifier.semantics { contentDescription = it } } ?: Modifier,
                    )
                    .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) {
                        onSelected(index)
                    }
                    .padding(
                        horizontal = if (options.fitLabels || options.narrowParts) {
                            DdiaryDimensions.space1
                        } else {
                            DdiaryDimensions.space2
                        },
                    ),
            ) {
                if (options.boldSelected) widthOfBothWeights(label)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (options.boldSelected && selected) FontWeight.Bold else null,
                    color = when {
                        !enabled -> scheme.onSurface.copy(alpha = DISABLED_ALPHA)
                        selected -> scheme.onSecondaryContainer
                        else -> scheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Unseen copies of [label], so that a part is as wide whether it is the selected, bold one or not. */
@Composable
private fun widthOfBothWeights(label: String) {
    listOf(null, FontWeight.Bold).forEach { weight ->
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = weight,
            maxLines = 1,
            modifier = Modifier
                .alpha(0f)
                .clearAndSetSemantics {},
        )
    }
}
