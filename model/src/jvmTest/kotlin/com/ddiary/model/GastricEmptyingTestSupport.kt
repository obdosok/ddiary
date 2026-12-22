package com.ddiary.model

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit

internal const val QUEUE_START_MS = 1_000_000_000L
internal const val MINUTE_MS = 60_000L
internal const val QUEUE_END_MINUTES = 720L

/** One item of Behavior 14's input table (spec 0011); illustrative inputs only, not measured values. */
internal data class QueueItem(
    val carbs: Double,
    val fat: Double,
    val protein: Double,
    val liquid: Boolean,
    val sugarsShare: Double?,
    val rescue: Boolean = false,
) {
    fun component() = AbsorptionComponent(carbs, fat, protein, liquid, sugarsShare, rescue)
}

/** The dictionary `F` of the case script in spec 0011 Behavior 14. */
internal object QueueItems {
    val dextrose6 = QueueItem(6.0, 0.0, 0.0, false, 1.0)
    val iceCream100 = QueueItem(22.0, 11.0, 4.0, false, 0.9)
    val chocolate50 = QueueItem(28.0, 15.0, 4.0, false, 0.9)
    val beer05 = QueueItem(18.0, 0.0, 2.0, true, 0.3)
    val soup300 = QueueItem(12.0, 12.0, 5.0, true, 0.3)
    val cake80 = QueueItem(40.0, 16.0, 5.0, false, 0.55)
    val whiteBun = QueueItem(35.0, 3.0, 6.0, false, 0.10)
    val spaghetti130 = QueueItem(40.0, 1.5, 7.0, false, 0.03)
    val buckwheat200 = QueueItem(40.0, 2.0, 8.0, false, 0.02)
    val cutlet100 = QueueItem(8.0, 15.0, 15.0, false, 0.0)
    val bun60 = QueueItem(30.0, 5.0, 5.0, false, 0.2)
    val dinnerBuckwheatCutlet = QueueItem(48.0, 17.0, 23.0, false, 0.02)
    val dextrose15Rescue = QueueItem(15.0, 0.0, 0.0, false, 1.0, rescue = true)
    val buckwheat20 = QueueItem(20.0, 1.0, 4.0, false, 0.02)
    val buckwheat62 = QueueItem(62.0, 3.0, 12.0, false, 0.02)
    val buckwheatCutlets767 = QueueItem(62.0, 39.0, 42.0, false, 0.02)
    val pancakes = QueueItem(60.0, 20.0, 12.0, false, 0.1)
    val ref4Fast = QueueItem(121.0, 5.0, 15.0, false, null)
    val ref4Slow = QueueItem(121.0, 22.0, 38.0, false, null)
    val pizza300 = QueueItem(90.0, 30.0, 35.0, false, 0.05)
    val pancakesCheeseHam = QueueItem(60.0, 30.0, 30.0, false, 0.1)
    val spaghettiBolognese350 = QueueItem(75.0, 20.0, 30.0, false, 0.08)
}

/** A one-component stored meal; illustrative inputs only. */
internal fun recordOf(
    carbs: Double,
    fat: Double,
    protein: Double,
    texture: MealTexture?,
    sugarsShare: Double?,
) = MealRecord(
    text = "meal",
    components = listOf(
        MealComponent(
            name = "component",
            naturalUnit = NaturalUnit.PORTION,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbs, proteinGrams = protein, fatGrams = fat),
            texture = texture,
            sugarsShare = sugarsShare,
        ),
    ),
)

internal fun buckwheatWithCutlets() = recordOf(62.0, 39.0, 42.0, MealTexture.SOLID, 0.02)

internal fun dextroseUnknownTexture() = recordOf(15.0, 0.0, 0.0, null, 1.0)

/** A meal of [items] eaten at [atMinutes] after [QUEUE_START_MS]. */
internal fun queueMeal(atMinutes: Long, vararg items: QueueItem, durationMinutes: Double? = null) =
    AbsorptionMeal(QUEUE_START_MS + atMinutes * MINUTE_MS, durationMinutes, items.map { it.component() })

internal fun appearanceOf(
    vararg meals: AbsorptionMeal,
    coefficients: GastricEmptyingCoefficients = GastricEmptyingCoefficients.PRIORS,
): CarbAppearance =
    GastricEmptying.appearanceOf(meals.toList(), QUEUE_START_MS + QUEUE_END_MINUTES * MINUTE_MS, coefficients)

/** Minutes from meal [index]'s own time to its 5 %, 50 % and 90 % absorbed. */
internal fun CarbAppearance.quantiles(index: Int, mealTimeMs: Long): List<Double> =
    listOf(0.05, 0.5, 0.9).map { fraction ->
        val reached = requireNotNull(absorbedFractionReachedAtMs(index, fraction)) { "meal $index not at $fraction" }
        (reached - mealTimeMs) / MINUTE_MS.toDouble()
    }

internal fun singleQuantiles(
    item: QueueItem,
    coefficients: GastricEmptyingCoefficients = GastricEmptyingCoefficients.PRIORS,
): List<Double> = appearanceOf(queueMeal(0, item), coefficients = coefficients).quantiles(0, QUEUE_START_MS)

internal fun singleHalf(
    item: QueueItem,
    coefficients: GastricEmptyingCoefficients = GastricEmptyingCoefficients.PRIORS,
): Double = singleQuantiles(item, coefficients)[1]
