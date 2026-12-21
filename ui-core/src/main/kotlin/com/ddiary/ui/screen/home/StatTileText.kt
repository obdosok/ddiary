package com.ddiary.ui.screen.home

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** One line that shrinks just enough to fit, never below its size at font scale 1.0 (spec 0013 section 7). */
@Composable
internal fun tileText(text: AnnotatedString, style: TextStyle, color: Color) {
    // Below font scale 1.0 the floor is the drawn size itself, so the min never exceeds the max.
    val minSize = (style.fontSize.value / LocalDensity.current.fontScale.coerceAtLeast(1f)).sp
    BasicText(
        text = text,
        style = style.copy(color = color),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(
            minFontSize = minSize,
            maxFontSize = style.fontSize,
            stepSize = AutoSizeStep,
        ),
    )
}

private val AutoSizeStep = 0.25.sp

internal fun tileValue(number: String, unit: String?, numberStyle: TextStyle, unitStyle: TextStyle): AnnotatedString =
    buildAnnotatedString {
        append(number)
        if (unit != null) {
            append(' ')
            val relativeSize = (unitStyle.fontSize.value / numberStyle.fontSize.value).em
            withStyle(unitStyle.toSpanStyle().copy(fontSize = relativeSize)) { append(unit) }
        }
    }

/** The same tile with its full [content], for a tile that has the extra meta line. */
@Composable
fun statTile(
    content: StatTileContent,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) = statTileOf(content, contentDescription, modifier)
