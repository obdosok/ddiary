package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ddiary.insights.RangeStatus
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Dark ink keeps the badge text readable on both range hues in light and dark schemes. */
private val BADGE_TEXT_COLOR = Color.Black

/**
 * Header range badge: hidden for in-range or no status, and text-labelled for below/above so
 * colour is never the only cue (UI spec 0014 section 2, section 7).
 */
@Composable
fun rangeBadge(status: RangeStatus?, modifier: Modifier = Modifier) {
    val textRes: Int
    val descriptionRes: Int
    when (status) {
        RangeStatus.BELOW -> {
            textRes = R.string.full_badge_low
            descriptionRes = R.string.full_badge_low_description
        }
        RangeStatus.ABOVE -> {
            textRes = R.string.full_badge_high
            descriptionRes = R.string.full_badge_high_description
        }
        RangeStatus.IN_RANGE, null -> return
    }
    val description = stringResource(descriptionRes)
    val colors = rememberRangeColors()
    val container = if (status == RangeStatus.BELOW) colors.low else colors.high
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = modifier.semantics {
            contentDescription = description
        },
        color = container,
        contentColor = BADGE_TEXT_COLOR,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = stringResource(textRes),
            modifier = Modifier.padding(
                horizontal = DdiaryDimensions.space2,
                vertical = DdiaryDimensions.space1,
            ),
            style = typography.meta,
            color = BADGE_TEXT_COLOR,
        )
    }
}
