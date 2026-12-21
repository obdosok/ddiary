package com.ddiary.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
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

@Composable
internal fun timelineRow(
    row: TimelineRowContent,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    thumbnail: (@Composable () -> Unit)? = null,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick, onClickLabel = onClickLabel) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        recordGlyph(kind = row.kind, modifier = Modifier.clearAndSetSemantics {})
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Row {
                Text(
                    text = row.title,
                    style = typography.valueTile,
                    color = colors.glucoseValue,
                    modifier = Modifier.alignByBaseline(),
                )
                if (row.unitText != null) {
                    Text(
                        text = row.unitText,
                        style = typography.meta,
                        color = colors.glucoseUnit,
                        modifier = Modifier
                            .alignByBaseline()
                            .padding(start = DdiaryDimensions.space1),
                    )
                }
            }
            if (row.subtitleText != null) {
                Text(
                    text = row.subtitleText,
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
            if (row.isOutOfRange) {
                outOfRangeMarker()
            }
        }
        thumbnail?.invoke()
        Text(
            text = row.eventTimeText,
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}

@Composable
private fun recordGlyph(kind: TimelineRecordKind, modifier: Modifier = Modifier) {
    val dataColors = DdiaryTheme.dataColors
    val color = when (kind) {
        TimelineRecordKind.GLUCOSE -> dataColors.dataFingerstick
        TimelineRecordKind.MEAL -> dataColors.dataMeal
        TimelineRecordKind.ACTIVITY -> dataColors.dataActivity
        TimelineRecordKind.INSULIN_BOLUS, TimelineRecordKind.INSULIN_BASAL -> dataColors.dataInsulin
    }
    Canvas(modifier = modifier.size(GLYPH_SIZE)) {
        val inset = GLYPH_INSET
        val path = Path()
        when (kind) {
            TimelineRecordKind.GLUCOSE -> {
                path.moveTo(size.width / 2f, inset)
                path.lineTo(size.width - inset, size.height / 2f)
                path.lineTo(size.width / 2f, size.height - inset)
                path.lineTo(inset, size.height / 2f)
                path.close()
                drawPath(path = path, color = color, style = Stroke(width = GLYPH_STROKE_WIDTH))
            }
            TimelineRecordKind.ACTIVITY -> drawRect(
                color = color,
                topLeft = Offset(inset, size.height / 2f - GLYPH_STROKE_WIDTH),
                size = Size(size.width - 2 * inset, 2 * GLYPH_STROKE_WIDTH),
            )
            TimelineRecordKind.MEAL -> drawCircle(
                color = color,
                radius = size.minDimension / 2f - inset,
            )
            TimelineRecordKind.INSULIN_BOLUS, TimelineRecordKind.INSULIN_BASAL -> {
                path.moveTo(inset, inset)
                path.lineTo(size.width - inset, inset)
                path.lineTo(size.width / 2f, size.height - inset)
                path.close()
                val style = if (kind == TimelineRecordKind.INSULIN_BOLUS) {
                    Fill
                } else {
                    Stroke(width = GLYPH_STROKE_WIDTH)
                }
                drawPath(path = path, color = color, style = style)
            }
        }
    }
}
