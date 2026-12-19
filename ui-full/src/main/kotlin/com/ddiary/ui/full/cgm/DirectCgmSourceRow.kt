package com.ddiary.ui.full.cgm

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.SourceId
import com.ddiary.ui.extension.HeaderSourceLink
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The "Libre 2 direct" row after the Level A rows of Settings → Data sources (UI spec 0010 section 2). */
@Composable
fun directCgmSourceRow(model: DirectCgmModel, onClick: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val pill = model.sensor?.pill
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = DdiaryDimensions.space2),
    ) {
        Text(
            text = stringResource(R.string.cgm_direct_row_title),
            style = typography.body,
            color = colors.glucoseValue,
        )
        Text(
            text = if (pill == null) stringResource(R.string.cgm_direct_not_set_up) else pillText(pill),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}

/**
 * The `cgm_direct` text of the header's source line; `null` for every other source (UI spec 0010 section 8).
 * It says "calibrated" while [calibrated] (a meter correction of at least 1 mg/dL applies), otherwise "factory".
 */
@Composable
fun directCgmHeaderSourceLabel(sourceId: SourceId, age: String, calibrated: Boolean = false): String? = when {
    sourceId != SourceId.CGM_DIRECT -> null
    calibrated -> stringResource(R.string.header_source_cgm_direct_calibrated, age)
    else -> stringResource(R.string.header_source_cgm_direct, age)
}

/** The "Sensor" link of the header's info popup for `cgm_direct` readings; `null` for every other source. */
@Composable
fun directCgmHeaderSourceLink(sourceId: SourceId, onOpen: () -> Unit): HeaderSourceLink? =
    if (sourceId == SourceId.CGM_DIRECT) {
        HeaderSourceLink(stringResource(R.string.header_source_cgm_direct_link), onOpen)
    } else {
        null
    }
