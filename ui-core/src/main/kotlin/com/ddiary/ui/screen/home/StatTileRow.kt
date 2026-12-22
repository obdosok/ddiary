package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

/**
 * Equal-width tiles separated by [HomeCardGap], all as tall as the tallest one at its natural height.
 * Not a `Row(IntrinsicSize.Min)`: the intrinsic height of an auto-size text does not match the height it is
 * measured at (it is 1 to 3 dp short at font scale 1.3), so the last tile line got the remainder and was
 * clipped (T10.63). A measurable can be measured once per pass, so the lookahead pass reads the natural height
 * and the main pass measures every tile at exactly that height.
 */
@Composable
internal fun statTileRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val naturalHeight = remember { IntArray(1) }
    LookaheadScope {
        Layout(content = content, modifier = modifier) { tiles, constraints ->
            val gap = HomeCardGap.roundToPx()
            val width = ((constraints.maxWidth - gap * (tiles.size - 1)) / tiles.size.coerceAtLeast(1)).coerceAtLeast(0)
            val placeables = if (isLookingAhead || naturalHeight[0] == 0) {
                val natural = Constraints(minWidth = width, maxWidth = width, maxHeight = constraints.maxHeight)
                tiles.map { it.measure(natural) }.also { measured ->
                    naturalHeight[0] = measured.maxOfOrNull { it.height } ?: 0
                }
            } else {
                tiles.map { it.measure(Constraints.fixed(width, naturalHeight[0])) }
            }
            layout(constraints.maxWidth, placeables.maxOfOrNull { it.height } ?: 0) {
                placeables.forEachIndexed { index, placeable -> placeable.placeRelative(index * (width + gap), 0) }
            }
        }
    }
}
