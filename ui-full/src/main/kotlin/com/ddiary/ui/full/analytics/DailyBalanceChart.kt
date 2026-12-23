package com.ddiary.ui.full.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.theme.DdiaryTypography
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val ISF_HEIGHT = 220.dp
private val INSULIN_HEIGHT = 90.dp
private val LABEL_SPACE = 8.dp
private const val BASAL_ALPHA = 0.45f
private const val LABEL_SPACING = 1.2f

@Composable
internal fun balanceColors(): BalanceColors {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val insulin = DdiaryTheme.dataColors.dataInsulin
    return BalanceColors(
        series = MaterialTheme.colorScheme.primary,
        grid = colors.divider,
        label = colors.glucoseUnit,
        bolus = insulin,
        basal = insulin.copy(alpha = BASAL_ALPHA),
    )
}

private fun numbers(locale: Locale, decimals: Int): NumberFormat = NumberFormat.getNumberInstance(locale).apply {
    minimumFractionDigits = decimals
    maximumFractionDigits = decimals
    isGroupingUsed = false
}

/** The measured axes of both charts and the common left margin that keeps their days aligned. */
internal class BalanceAxes(val isf: DrawnAxis, val insulin: DrawnAxis, val left: Float)

@Composable
internal fun balanceAxes(days: List<DailyBalancePoint>, unit: DisplayUnit, measurer: TextMeasurer): BalanceAxes {
    val locale = LocalConfiguration.current.locales[0]
    val style = DdiaryTypography.from(MaterialTheme.typography).meta.copy(color = balanceColors().label)
    fun drawn(axis: BalanceAxis): DrawnAxis {
        val format = numbers(locale, axis.decimals)
        return DrawnAxis(axis, axis.ticks.map { measurer.measure(format.format(it), style) })
    }
    val isf = drawn(isfAxis(days, unit))
    val insulin = drawn(insulinAxis(days))
    val widest = (isf.labels + insulin.labels).maxOf { it.size.width }
    return BalanceAxes(isf, insulin, widest + with(LocalDensity.current) { LABEL_SPACE.toPx() })
}

/** The daily values and the 10-day median, read as its first and last median with their dates. */
@Composable
internal fun isfChart(days: List<DailyBalancePoint>, unit: DisplayUnit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = balanceColors()
    val measurer = rememberTextMeasurer()
    val axes = balanceAxes(days, unit, measurer)
    val style = DdiaryTypography.from(MaterialTheme.typography).meta.copy(color = colors.label)
    val months = days.withIndex().filter { it.value.date.dayOfMonth == 1 }.map {
        val name = it.value.date.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale).trimEnd('.')
        it.index to measurer.measure(name, style)
    }
    val values = days.map { day ->
        day.isfMgDlPerU?.let { isfInUnit(it, unit) } to day.medianMgDlPerU?.let { isfInUnit(it, unit) }
    }
    val description = isfDescription(days, unit)
    Canvas(modifier.fillMaxWidth().height(ISF_HEIGHT).clearAndSetSemantics { contentDescription = description }) {
        drawIsf(values, months, axes.isf, axes.left, colors)
    }
}

@Composable
internal fun insulinChart(days: List<DailyBalancePoint>, unit: DisplayUnit, modifier: Modifier = Modifier) {
    val colors = balanceColors()
    val axes = balanceAxes(days, unit, rememberTextMeasurer())
    // Taller at a large font scale, so the y labels do not run into each other.
    val labelsHeight = with(LocalDensity.current) { axes.insulin.labels.sumOf { it.size.height }.toDp() }
    Canvas(modifier.fillMaxWidth().height(max(INSULIN_HEIGHT, labelsHeight * LABEL_SPACING))) {
        drawInsulin(days, axes.insulin, axes.left, colors)
    }
}

@Composable
private fun isfDescription(days: List<DailyBalancePoint>, unit: DisplayUnit): String {
    val locale = LocalConfiguration.current.locales[0]
    val medians = days.filter { it.medianMgDlPerU != null }
    if (medians.isEmpty()) return stringResource(R.string.analytics_isf_title)
    val number = numbers(locale, if (unit == DisplayUnit.MMOL_L) 1 else 0)
    val date = DateTimeFormatter.ofPattern("d MMM", locale)
    fun value(day: DailyBalancePoint) = number.format(isfInUnit(requireNotNull(day.medianMgDlPerU), unit))
    return stringResource(
        R.string.analytics_isf_description,
        value(medians.first()),
        date.format(medians.first().date),
        value(medians.last()),
        date.format(medians.last().date),
    )
}
