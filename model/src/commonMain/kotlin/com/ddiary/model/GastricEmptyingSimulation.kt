package com.ddiary.model

import com.ddiary.domain.meal.Macronutrients
import kotlin.math.exp

/**
 * One deterministic run of the gastric emptying queue of spec 0011 Behavior 14 (docs/specs/0011-model.md), in
 * minutes after the first meal, with steps of at most 1 min that also stop at every meal start, meal end and
 * lag end. Each cluster has a liquid phase emptying at R_L and a pool of solid carbs plus all fat and protein
 * emptying at R after the lag L; carbs leaving the stomach appear through a first-order gut stage.
 */
internal class GastricEmptyingSimulation(
    meals: List<AbsorptionMeal>,
    endMs: Long,
    private val coefficients: GastricEmptyingCoefficients,
) {
    private val originMs = meals.minOf { it.timeMs }
    private val endMinute = (endMs - originMs) / MS_PER_MINUTE
    private val mealStates = meals.mapIndexed { index, meal -> MealState(index, meal) }
    private val waiting = ArrayDeque(mealStates.sortedBy { it.start })
    private val parts = mealStates.flatMap { it.parts }
    private val clusters = mutableListOf<Cluster>()

    private val minutes = ArrayList<Double>()
    private val absorbed = ArrayList<Double>()
    private val onBoard = ArrayList<Double>()
    private val mealAbsorbed = mealStates.map { ArrayList<Double>() }

    fun run(): CarbAppearance {
        var now = 0.0
        record(now)
        while (now < endMinute) {
            while (waiting.isNotEmpty() && waiting.first().start <= now) admit(waiting.removeFirst(), now)
            val next = nextBoundary(now)
            val step = next - now
            eat(now, next)
            clusters.forEach { empty(it, now, step) }
            parts.forEach { digest(it, step) }
            now = next
            record(now)
        }
        return CarbAppearance(
            originMs = originMs,
            minutes = minutes.toDoubleArray(),
            absorbed = absorbed.toDoubleArray(),
            onBoard = onBoard.toDoubleArray(),
            mealAbsorbed = mealAbsorbed.map { it.toDoubleArray() },
            mealCarbs = mealStates.map { state -> state.parts.sumOf { it.carbs } }.toDoubleArray(),
        )
    }

    // A meal joins the newest non-rescue cluster while its stomach is not empty; rescue carbs open their own.
    private fun admit(meal: MealState, now: Double) {
        meal.admitted = true
        val (rescue, normal) = meal.parts.partition { it.rescue }
        if (normal.isNotEmpty()) {
            val open = clusters.lastOrNull { !it.rescue }?.takeUnless { it.isEmpty() }
            (open ?: Cluster(rescue = false, start = now).also { clusters.add(it) }).parts.addAll(normal)
        }
        if (rescue.isNotEmpty()) clusters.add(Cluster(rescue = true, start = now).also { it.parts.addAll(rescue) })
    }

    private fun nextBoundary(now: Double): Double {
        val candidates = buildList {
            add(now + MAX_STEP_MINUTES)
            add(endMinute)
            waiting.firstOrNull()?.let { add(it.start) }
            mealStates.filter { it.admitted }.forEach { add(it.start + it.duration) }
            clusters.forEach { add(it.start + coefficients.lagMinutes) }
        }
        return candidates.filter { it > now }.min()
    }

    // A meal with a duration flows in evenly over it; one without flows in at once.
    private fun eat(now: Double, next: Double) {
        clusters.forEach { cluster ->
            cluster.parts.filter { it.uneaten > 0.0 }.forEach { part ->
                val meal = part.meal
                val share = if (meal.duration <= 0.0 || next >= meal.start + meal.duration) {
                    part.uneaten
                } else {
                    minOf(part.uneaten, (next - now) / meal.duration)
                }
                part.liquid += part.carbs * part.dissolved * share
                part.pool += part.carbs * (1.0 - part.dissolved) * share
                cluster.nonCarbKcal += part.nonCarbKcal * share
                part.uneaten = if (share == part.uneaten) 0.0 else part.uneaten - share
            }
        }
    }

    private fun empty(cluster: Cluster, now: Double, step: Double) {
        val liquidKcal = cluster.parts.sumOf { it.liquid } * KCAL_PER_GRAM_CARBS
        val liquidOut = outShare(liquidKcal, coefficients.liquidKcalPerHour, step)
        cluster.parts.forEach { part ->
            val out = if (liquidOut == 1.0) part.liquid else part.liquid * liquidOut
            part.leftStomach += out
            part.liquid = if (liquidOut == 1.0) 0.0 else part.liquid - out
        }
        if (now < cluster.start + coefficients.lagMinutes) return
        val poolKcal = cluster.parts.sumOf { it.pool } * KCAL_PER_GRAM_CARBS + cluster.nonCarbKcal
        val poolOut = outShare(poolKcal, coefficients.poolKcalPerHour, step)
        cluster.parts.forEach { part ->
            val out = if (poolOut == 1.0) part.pool else part.pool * poolOut
            part.leftStomach += out
            part.pool = if (poolOut == 1.0) 0.0 else part.pool - out
        }
        cluster.nonCarbKcal = if (poolOut == 1.0) 0.0 else cluster.nonCarbKcal * (1.0 - poolOut)
    }

    // The share of [kcal] that leaves at [kcalPerHour] within [step]; 1.0 exactly when the phase empties.
    private fun outShare(kcal: Double, kcalPerHour: Double, step: Double): Double {
        if (kcal <= 0.0) return 0.0
        val capacity = kcalPerHour / MINUTES_PER_HOUR * step
        return if (capacity >= kcal) 1.0 else capacity / kcal
    }

    // Exact first-order gut stage for an inflow spread evenly over the step.
    private fun digest(part: Part, step: Double) {
        val inflowPerMinute = part.leftStomach / step
        val decay = exp(-step / part.gutMeanMinutes)
        val gut = part.gut * decay + inflowPerMinute * part.gutMeanMinutes * (1.0 - decay)
        part.absorbed += part.gut + part.leftStomach - gut
        part.gut = gut
        part.leftStomach = 0.0
    }

    private fun record(now: Double) {
        minutes.add(now)
        absorbed.add(parts.sumOf { it.absorbed })
        onBoard.add(parts.sumOf { it.onBoard })
        mealStates.forEach { meal -> mealAbsorbed[meal.index].add(meal.parts.sumOf { it.absorbed }) }
    }

    private inner class MealState(val index: Int, meal: AbsorptionMeal) {
        val start: Double = (meal.timeMs - originMs) / MS_PER_MINUTE
        val duration: Double = meal.durationMinutes ?: 0.0
        val parts: List<Part> = meal.components.map { Part(this, it) }
        var admitted = false
    }

    private class Part(val meal: MealState, component: AbsorptionComponent) {
        val rescue = component.rescue
        val carbs = component.carbsGrams
        val nonCarbKcal = component.fatGrams * Macronutrients.KCAL_PER_GRAM_FAT +
            component.proteinGrams * Macronutrients.KCAL_PER_GRAM_PROTEIN

        // Rescue carbs take delta = 1 and s = 1; an unknown s counts as 0 (spec 0011 Behavior 14).
        private val sugarsShare = if (rescue) 1.0 else component.sugarsShare ?: 0.0
        val dissolved = if (rescue || component.liquid) 1.0 else dissolvedFraction(sugarsShare)
        val gutMeanMinutes = GUT_FLOOR_MINUTES + (1.0 - sugarsShare) * DIGESTION_MINUTES

        var uneaten = 1.0
        var liquid = 0.0
        var pool = 0.0
        var leftStomach = 0.0
        var gut = 0.0
        var absorbed = 0.0

        val onBoard: Double
            get() = uneaten * carbs + liquid + pool + leftStomach + gut
    }

    private class Cluster(val rescue: Boolean, val start: Double) {
        val parts = mutableListOf<Part>()
        var nonCarbKcal = 0.0

        // Empty only when nothing is left to flow in, in the liquid phase or in the pool; no threshold.
        fun isEmpty(): Boolean =
            nonCarbKcal == 0.0 && parts.all { it.uneaten == 0.0 && it.liquid == 0.0 && it.pool == 0.0 }
    }

    private companion object {
        const val MS_PER_MINUTE = 60_000.0
        const val MINUTES_PER_HOUR = 60.0
        const val KCAL_PER_GRAM_CARBS = Macronutrients.KCAL_PER_GRAM_CARBS

        // Behavior 14 asks for steps of at most 1 min (docs/specs/0011-model.md).
        const val MAX_STEP_MINUTES = 1.0

        // evidence `hypothesis`: delta_o, dissolved fraction at s <= s_lo, spec 0011 Behavior 14.
        const val DISSOLVED_FLOOR = 0.35

        // evidence `hypothesis`: s_lo, start of the sugars ramp, spec 0011 Behavior 14 (docs/specs/0011-model.md).
        const val SUGARS_RAMP_LOW = 0.2

        // evidence `hypothesis`: s_hi, end of the sugars ramp, spec 0011 Behavior 14 (docs/specs/0011-model.md).
        const val SUGARS_RAMP_HIGH = 0.8

        // evidence `hypothesis`: T_A, gut floor, spec 0011 Behavior 14 (docs/specs/0011-model.md).
        const val GUT_FLOOR_MINUTES = 10.0

        // evidence `hypothesis`: D_G, extra digestion of non-sugar carbs, spec 0011 Behavior 14.
        const val DIGESTION_MINUTES = 25.0

        fun dissolvedFraction(sugarsShare: Double): Double {
            val ramp = ((sugarsShare - SUGARS_RAMP_LOW) / (SUGARS_RAMP_HIGH - SUGARS_RAMP_LOW)).coerceIn(0.0, 1.0)
            return DISSOLVED_FLOOR + (1.0 - DISSOLVED_FLOOR) * ramp
        }
    }
}
