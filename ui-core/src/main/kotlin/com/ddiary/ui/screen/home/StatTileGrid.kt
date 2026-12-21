package com.ddiary.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import com.ddiary.ui.R
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.extension.HomeTileLine
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Home stat tiles in spec 0013 order: Insulin, then Meal, then Last 24 h, then the extra-tile slot
 * as the last equal-width cell of the same row. A tap on a meal opens that meal through [onMealClick].
 */
@Composable
internal fun statTileGrid(
    tiles: HomeTilesUi,
    modifier: Modifier = Modifier,
    onMealClick: (String) -> Unit = {},
    extraTile: (@Composable () -> Unit)? = null,
    slots: ChartSlots = ChartSlots(),
) {
    val insulinUnit = unitOf(R.string.unit_insulin_value)
    val meal = tiles.meal
    val mealClick: (() -> Unit)? = meal?.let { tile -> { onMealClick(tile.id) } }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(HomeCardGap),
    ) {
        statTileOf(
            content = StatTileContent(
                label = stringResource(R.string.home_tile_insulin),
                valueText = tiles.insulinDoseText ?: NO_VALUE_PLACEHOLDER,
                secondaryText = tiles.insulinAge?.let { ageText(it, short = true) },
                valueUnit = insulinUnit.takeIf { tiles.insulinDoseText != null },
                extraText = slots.tiles.insulinLine?.text,
            ),
            contentDescription = insulinTileDescription(tiles)
                .withSuffix(slots.tiles.insulinLine),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(
                    slots.tiles.insulinOnClick?.let { Modifier.clickable(role = Role.Button, onClick = it) }
                        ?: Modifier,
                ),
        )
        slots.tiles.insulinOverlay?.invoke()
        val mealModifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .then(if (mealClick != null) Modifier.clickable(role = Role.Button, onClick = mealClick) else Modifier)
        statTileOf(
            content = StatTileContent(
                label = stringResource(R.string.home_tile_meal),
                valueText = mealValueText(meal),
                secondaryText = meal?.let { ageText(it.age, short = true) },
                valueUnit = unitOf(R.string.home_tile_meal_carbs).takeIf { meal?.carbsText != null },
                extraText = slots.tiles.foodLine?.text,
            ),
            contentDescription = mealTileDescription(meal, slots.tiles.foodLine),
            modifier = mealModifier,
        )
        last24hTile(tiles, insulinUnit, Modifier.weight(1f).fillMaxHeight())
        extraTile?.let { tile ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                propagateMinConstraints = true,
            ) {
                tile()
            }
        }
    }
}

@Composable
private fun last24hTile(tiles: HomeTilesUi, insulinUnit: String, modifier: Modifier) {
    val total = tiles.insulinLast24hText
    statTileOf(
        content = StatTileContent(
            label = stringResource(R.string.home_tile_insulin_24h),
            valueText = total ?: NO_VALUE_PLACEHOLDER,
            secondaryText = total?.let { stringResource(R.string.home_tile_insulin_24h_secondary) },
            valueUnit = insulinUnit.takeIf { total != null },
            extraText = total?.let { stringResource(R.string.home_tile_24h_carbs, tiles.carbsLast24hText) },
        ),
        contentDescription = last24hTileDescription(tiles),
        modifier = modifier,
    )
}

@Composable
private fun insulinTileDescription(tiles: HomeTilesUi): String {
    val doseText = tiles.insulinDoseText
    val age = tiles.insulinAge
    if (doseText == null || age == null) {
        return stringResource(R.string.home_tile_insulin_content_description_no_dose)
    }
    val units = spokenUnits(tiles.insulinDosePluralCount ?: 0, doseText)
    return stringResource(R.string.home_tile_insulin_content_description, units, spokenAge(age))
}

@Composable
private fun mealValueText(meal: HomeMealTileUi?): String = when {
    meal == null -> NO_VALUE_PLACEHOLDER
    meal.carbsText == null -> stringResource(R.string.history_row_carbs_not_set)
    else -> meal.carbsText
}

/** The unit part of a "%1$s unit" template, so the number and its unit can take different tile styles. */
@Composable
private fun unitOf(templateRes: Int): String = stringResource(templateRes, "").trim()

/** Null when carbs are not set: the tile then speaks its visible texts, as there is no spoken copy for that case. */
@Composable
private fun mealTileDescription(meal: HomeMealTileUi?, line: HomeTileLine?): String? = when {
    meal == null -> stringResource(R.string.home_tile_meal_content_description_no_meal).withSuffix(line)
    meal.carbsText == null -> null
    else -> stringResource(R.string.home_tile_meal_content_description, meal.carbsText, spokenAge(meal.age))
        .withSuffix(line)
}

private fun String.withSuffix(line: HomeTileLine?): String = if (line == null) this else "$this, ${line.spokenSuffix}"


@Composable
private fun last24hTileDescription(tiles: HomeTilesUi): String {
    val totalText = tiles.insulinLast24hText
        ?: return stringResource(R.string.home_tile_insulin_24h_content_description_placeholder)
    val units = spokenUnits(tiles.insulinLast24hPluralCount ?: 0, totalText)
    return stringResource(R.string.home_tile_insulin_24h_content_description, units, tiles.carbsLast24hText)
}

/**
 * Level A stat tile reused by `:ui-full` tiles so both editions share the same anatomy. A null
 * [contentDescription] keeps the visible texts as the spoken content; a tap handler goes in [modifier].
 * Inside a tile the horizontal padding is 8 dp so the texts keep their room (spec 0013 section 2).
 */
@Composable
fun statTile(
    label: String,
    valueText: String,
    secondaryText: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) = statTileOf(StatTileContent(label, valueText, secondaryText), contentDescription, modifier)

/**
 * The texts of one stat tile. With a [valueUnit] the value line draws [valueText] in the tile value style
 * and the unit in the meta style; [extraText] is one more meta line below [secondaryText].
 */
data class StatTileContent(
    val label: String,
    val valueText: String,
    val secondaryText: String?,
    val valueUnit: String? = null,
    val extraText: String? = null,
)

@Composable
internal fun statTileOf(
    content: StatTileContent,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val spokenModifier = if (contentDescription != null) {
        Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    homeCard(
        modifier = modifier
            .fillMaxWidth()
            .then(spokenModifier),
    ) {
        Column(
            modifier = Modifier.padding(StatTilePadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            tileText(AnnotatedString(content.label), typography.meta, colors.glucoseUnit)
            tileText(
                tileValue(content.valueText, content.valueUnit, typography.valueTile, typography.meta),
                typography.valueTile,
                colors.glucoseValue,
            )
            if (content.secondaryText != null) {
                tileText(AnnotatedString(content.secondaryText), typography.meta, colors.glucoseUnit)
            }
            if (content.extraText != null) {
                tileText(AnnotatedString(content.extraText), typography.meta, colors.glucoseUnit)
            }
        }
    }
}

private const val NO_VALUE_PLACEHOLDER = "\u2014"

private val StatTilePadding = PaddingValues(
    horizontal = DdiaryDimensions.space2,
    vertical = HomeCardPadding.calculateTopPadding(),
)
