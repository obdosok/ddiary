package com.ddiary.diary

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The key "Usually together with" compares names by: the part before the first "(" or ",", so "Bread (white), slice"
 * is "Bread"; the whole name when that part is blank (docs/specs/0004-diary.md).
 */
fun togetherNameKey(name: String): String =
    Favourite.nameKey(name.substringBefore('(').substringBefore(',')).ifEmpty { Favourite.nameKey(name) }

/**
 * Up to three names that co-occur with the already added names in past baskets (docs/specs/0004-diary.md, D183).
 * A basket is the union of the names of a cluster of meals, each within 30 minutes of the previous one; a meal's
 * names are its component names, or its title when it has no components. Names and times only (Level A).
 */
class SuggestTogetherUseCase(private val meals: MealRepository) {

    fun observe(added: List<String>): Flow<List<TogetherSuggestion>> {
        val addedKeys = added.map { togetherNameKey(it) }.filter { it.isNotEmpty() }.toSet()
        return meals.observeLatestMeals(READ_LIMIT).map { latest ->
            if (addedKeys.isEmpty()) emptyList() else rank(latest, addedKeys)
        }
    }

    private fun rank(latest: List<MealReading>, addedKeys: Set<String>): List<TogetherSuggestion> {
        val sorted = latest.sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        val newest = HashMap<String, Occurrence>()
        val counts = HashMap<String, Int>()
        clusters(sorted).forEach { cluster ->
            val occurrences = cluster.flatMap { it.occurrences() }
            occurrences.forEach { occurrence ->
                val known = newest[occurrence.key]
                if (known == null || occurrence.utcEpochMs >= known.utcEpochMs) newest[occurrence.key] = occurrence
            }
            val basket = occurrences.map { it.key }.toSet()
            if (basket.any { it in addedKeys }) {
                (basket - addedKeys).forEach { counts[it] = counts.getOrDefault(it, 0) + 1 }
            }
        }
        val byCountThenNewest = compareByDescending<String> { counts.getValue(it) }
            .thenByDescending { newest.getValue(it).utcEpochMs }
        return counts.filterValues { it >= MIN_COUNT }.keys
            .sortedWith(byCountThenNewest)
            .take(MAX_ROWS)
            .map { key ->
                val occurrence = newest.getValue(key)
                TogetherSuggestion(occurrence.component.name, counts.getValue(key), occurrence.component)
            }
    }

    private fun clusters(sorted: List<MealReading>): List<List<MealReading>> {
        val result = mutableListOf<MutableList<MealReading>>()
        sorted.forEach { reading ->
            val last = result.lastOrNull()
            if (last != null && reading.eventTime.utcEpochMs - last.last().eventTime.utcEpochMs <= CLUSTER_MS) {
                last += reading
            } else {
                result += mutableListOf(reading)
            }
        }
        return result
    }

    private class Occurrence(val key: String, val utcEpochMs: Long, val component: RepeatComponent)

    private fun MealReading.occurrences(): List<Occurrence> {
        val time = eventTime.utcEpochMs
        val title = meal.text.trim()
        val found = if (meal.components.isNotEmpty()) {
            meal.components.map {
                Occurrence(togetherNameKey(it.name), time, it.scale(meal.portionFactor).toRepeatComponent())
            }
        } else {
            listOf(Occurrence(togetherNameKey(title), time, titleComponent(title)))
        }
        return found.filter { it.key.isNotEmpty() }
    }

    private fun MealReading.titleComponent(title: String) = RepeatComponent(
        name = title,
        naturalUnit = NaturalUnit.PORTION,
        unitCount = 1.0,
        carbsGramsPerUnit = meal.reportedCarbsGrams,
        proteinGramsPerUnit = meal.reportedProteinGrams,
        fatGramsPerUnit = meal.reportedFatGrams,
        gramsPerUnit = null,
        texture = null,
        isDish = false,
        macroSource = MacroSource.HISTORY,
        sugarsShare = null,
    )

    private companion object {
        const val READ_LIMIT = 300L
        const val MIN_COUNT = 2
        const val MAX_ROWS = 3
        const val CLUSTER_MS = 30L * 60L * 1_000L
    }
}
