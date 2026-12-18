package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ddiary.ui.theme.DdiaryDimensions

/** Inner padding of every Home card (docs/specs/ui/0013-home-and-app-shell.md section 2, Home layout). */
internal val HomeCardPadding = PaddingValues(
    horizontal = DdiaryDimensions.space3,
    vertical = DdiaryDimensions.space2,
)

/** Gap between the Home blocks: header, tiles, basal row, chart card. */
internal val HomeCardGap = DdiaryDimensions.space2

/** The one card style of Home (container colour and radius) shared by header, tiles, basal row and chart. */
@Composable
internal fun homeCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        content = content,
    )
}
