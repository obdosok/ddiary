package com.ddiary.ui.screen.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.theme.DdiaryTypography

private val GLYPH_SIZE = 20.dp
private const val GLYPH_INSET = 2f
private const val GLYPH_STROKE_WIDTH = 2f

/**
 * One record row for Home (and later History) with its type glyph, value + unit, neutral
 * out-of-range marker, and trailing time (design system section 6).
 */
@Composable
internal fun timelineRow(
    valueText: String,
    unitText: String,
    eventTimeText: String,
    isOutOfRange: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        fingerstickGlyph(Modifier.clearAndSetSemantics {})
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Row {
                Text(
                    text = valueText,
                    style = typography.valueTile,
                    color = colors.glucoseValue,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    text = unitText,
                    style = typography.meta,
                    color = colors.glucoseUnit,
                    modifier = Modifier
                        .alignByBaseline()
                        .padding(start = DdiaryDimensions.space1),
                )
            }
            if (isOutOfRange) {
                outOfRangeMarker()
            }
        }
        Text(
            text = eventTimeText,
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}

@Composable
private fun fingerstickGlyph(modifier: Modifier = Modifier) {
    val color = DdiaryTheme.dataColors.dataFingerstick
    Canvas(modifier = modifier.size(GLYPH_SIZE)) {
        val inset = GLYPH_INSET
        val path = Path().apply {
            moveTo(size.width / 2f, inset)
            lineTo(size.width - inset, size.height / 2f)
            lineTo(size.width / 2f, size.height - inset)
            lineTo(inset, size.height / 2f)
            close()
        }
        drawPath(path = path, color = color, style = Stroke(width = GLYPH_STROKE_WIDTH))
    }
}
