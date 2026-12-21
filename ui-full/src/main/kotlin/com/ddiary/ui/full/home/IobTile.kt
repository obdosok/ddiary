package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.extension.HomeTileLine
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryDimensions
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToLong

internal class IobTile(
    val line: HomeTileLine,
    val cobLine: HomeTileLine,
    val onClick: () -> Unit,
    val overlay: @Composable () -> Unit,
)

@Composable
internal fun rememberIobTile(iob: HomeIobState): IobTile {
    var popupOpen by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val noValue = stringResource(R.string.home_tile_model_no_value)
    val label = stringResource(R.string.home_tile_iob, iobValueText(iob, locale, noValue))
    val line = HomeTileLine(label, iobSpokenText(iob, locale))
    val cobLabel = stringResource(R.string.home_tile_cob, cobValueText(iob, locale, noValue))
    return IobTile(
        line = line,
        cobLine = HomeTileLine(cobLabel, cobSpokenText(iob, locale)),
        onClick = { popupOpen = true },
        overlay = { if (popupOpen) iobPopup(iob) { popupOpen = false } },
    )
}

private fun iobValueText(iob: HomeIobState, locale: Locale, noValue: String): String = when (iob) {
    is HomeIobState.Measured -> if (iob.units < IOB_ZERO_BELOW) "0" else String.format(locale, "%.1f", iob.units)
    HomeIobState.Failed -> noValue
}

private fun cobValueText(iob: HomeIobState, locale: Locale, noValue: String): String = when (iob) {
    is HomeIobState.Measured -> String.format(locale, "%d", iob.cobGrams.roundToLong())
    HomeIobState.Failed -> noValue
}

@Composable
private fun cobSpokenText(iob: HomeIobState, locale: Locale): String = when (iob) {
    HomeIobState.Failed -> stringResource(R.string.home_tile_model_no_data, stringResource(R.string.home_cob_name))
    is HomeIobState.Measured ->
        stringResource(R.string.home_tile_cob_content_description, cobValueText(iob, locale, ""))
}

@Composable
private fun iobSpokenText(iob: HomeIobState, locale: Locale): String = when (iob) {
    HomeIobState.Failed -> stringResource(
        R.string.home_tile_model_no_data,
        stringResource(R.string.home_iob_name),
    )
    is HomeIobState.Measured -> {
        val valueText = iobValueText(iob, locale, "")
        val whole = iob.units < IOB_ZERO_BELOW || iob.units == floor(iob.units)
        val count = if (whole) iob.units.toInt() else FRACTION_PLURAL_COUNT
        stringResource(
            R.string.home_tile_iob_content_description,
            pluralStringResource(CoreR.plurals.home_tile_insulin_units, count, valueText),
            stringResource(iob.curve.spokenRes()),
        )
    }
}

private fun IobCurveOrigin.spokenRes() = when (this) {
    IobCurveOrigin.DEFAULT -> R.string.home_tile_iob_curve_default
    IobCurveOrigin.MANUAL -> R.string.home_tile_iob_curve_manual
}

@Composable
private fun iobPopup(iob: HomeIobState, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.home_model_popup_title)) },
        text = {
            Column {
                Text(stringResource(R.string.home_model_popup_iob))
                if (iob is HomeIobState.Measured) {
                    val curve = when (iob.curve) {
                        IobCurveOrigin.DEFAULT -> R.string.home_model_popup_curve_default
                        IobCurveOrigin.MANUAL -> R.string.home_model_popup_curve_manual
                    }
                    Text(stringResource(curve), Modifier.padding(top = DdiaryDimensions.space2))
                }
                Text(stringResource(R.string.home_model_popup_cob), Modifier.padding(top = DdiaryDimensions.space2))
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.home_model_popup_close)) } },
    )
}

private const val IOB_ZERO_BELOW = 0.05
private const val FRACTION_PLURAL_COUNT = 2
