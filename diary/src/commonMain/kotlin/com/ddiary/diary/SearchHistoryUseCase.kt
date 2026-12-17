package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Local Level A History search across all history: manual glucose readings, active insulin doses
 * (air shots included), and active meals matching the app-language event-type words, the insulin
 * name, the injection site name, or meal text and component names, case-insensitively
 * (docs/specs/ui/0004-history-and-edit.md). Results use the History ordering and local-day grouping
 * with no paging (`hasMore = false`).
 */
class SearchHistoryUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val mealRepository: MealRepository,
) {
    fun search(query: String, terms: HistorySearchTerms): Flow<HistoryFeed> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return flowOf(HistoryFeed(days = emptyList(), hasMore = false))
        val filter = HistorySearchFilter(
            query = normalized,
            matchGlucose = contains(normalized, terms.glucose, terms.fingerstick),
            matchBolus = contains(normalized, terms.bolus, terms.insulin),
            matchBasal = contains(normalized, terms.basal, terms.insulin),
            matchMeal = contains(normalized, terms.meal),
            matchedSites = terms.siteLabels
                .filterValues { it.lowercase().contains(normalized) }
                .keys
                .map { it.value }
                .toSet(),
        )
        return combine(
            glucoseRepository.observeSearchReadings(SourceId.MANUAL, filter),
            insulinRepository.observeSearchDoses(filter),
            mealRepository.observeMealsMatching(if (filter.matchMeal) "" else normalized),
        ) { readings, doses, meals ->
            val records = buildList {
                addAll(readings.filter { it.source == SourceId.MANUAL }.map(HistoryRecord::Glucose))
                addAll(doses.map(HistoryRecord::Insulin))
                addAll(meals.map(HistoryRecord::Meal))
            }
            buildHistoryFeed(records, hasMore = false)
        }
    }

    private fun contains(query: String, vararg words: String): Boolean =
        words.any { it.lowercase().contains(query) }
}
