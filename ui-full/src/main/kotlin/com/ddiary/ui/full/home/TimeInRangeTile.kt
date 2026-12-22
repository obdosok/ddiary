package com.ddiary.ui.full.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.insights.TimeInRange
import com.ddiary.ui.full.R
import com.ddiary.ui.screen.home.StatTileContent
import com.ddiary.ui.screen.home.statTile
import kotlin.math.roundToInt

private const val LOW_COVERAGE_THRESHOLD = 0.70
private const val PERCENT_SCALE = 100

/**
 * Home TIR 24 h tile using the Level A stat tile: empty while loading, "—" with no data, and the
 * whole percent with the range or low-coverage meta (UI spec 0014 sections 2, 3 and 7).
 */
@Composable
fun timeInRangeTile(
    tir: TimeInRange?,
    rangeText: String,
    rangeDescription: String,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.full_tir_title)
    val valueText: String
    val secondaryText: String?
    val description: String
    var belowText: String? = null
    when (tir) {
        null -> {
            valueText = ""
            secondaryText = null
            description = title
        }
        TimeInRange.NoData -> {
            valueText = stringResource(R.string.full_tir_no_data)
            secondaryText = null
            description = title
        }
        is TimeInRange.Measured -> {
            valueText = stringResource(R.string.full_tir_value, tir.percent)
            // Under low coverage the below share is too thin to trust, so it hides with the range (UI spec 0014).
            if (tir.coverage < LOW_COVERAGE_THRESHOLD) {
                secondaryText = stringResource(R.string.full_tir_coverage, (tir.coverage * PERCENT_SCALE).toInt())
            } else {
                secondaryText = rangeText
                belowText = stringResource(R.string.full_tir_below, (tir.belowShare * PERCENT_SCALE).roundToInt())
            }
            description = stringResource(R.string.full_tir_content_description, tir.percent, rangeDescription)
        }
    }
    statTile(
        content = StatTileContent(title, valueText, secondaryText, extraText = belowText),
        contentDescription = description,
        modifier = modifier,
    )
}
