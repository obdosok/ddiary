package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * One line that keeps its theme size when its width fits, else shrinks just enough to fit, never below its size
 * at font scale 1.0 (spec 0013 section 7). Not `TextAutoSize`: it shrank fitting texts, and its intrinsic height
 * differed from its measured height (T10.63).
 */
@Composable
internal fun tileText(text: AnnotatedString, style: TextStyle, color: Color) {
    val measurer = rememberTextMeasurer()
    // Below font scale 1.0 the floor is the drawn size itself, so the min never exceeds the max.
    val minSize = style.fontSize.value / LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints {
        val maxWidth = constraints.maxWidth
        val fitted = remember(text, style, maxWidth, minSize, measurer) {
            fittedSize(text, style, maxWidth, minSize, measurer)
        }
        BasicText(
            text = text,
            style = style.copy(fontSize = fitted, color = color),
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun fittedSize(
    text: AnnotatedString,
    style: TextStyle,
    maxWidth: Int,
    minSize: Float,
    measurer: TextMeasurer,
): TextUnit {
    var size = style.fontSize.value
    while (size > minSize) {
        val width = measurer.measure(text, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1).size.width
        if (width <= maxWidth) break
        size -= AutoSizeStep.value
    }
    return size.coerceAtLeast(minSize).sp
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
