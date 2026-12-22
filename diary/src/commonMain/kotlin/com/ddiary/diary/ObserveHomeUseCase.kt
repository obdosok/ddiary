package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Observes the Home read model: latest manual glucose, the last bolus (never a basal dose), the
 * last-24-hour bolus insulin total and carbohydrate total of active meals, the newest active meal,
 * and the three latest records across manual glucose, insulin, and active meals by UTC instant
 * (docs/specs/0004-diary.md; UI spec 0013). The meal comes from the same bounded
 * [MealRepository.observeLatestMeals] read as the latest records, so no extra scan. [refresh]
 * re-emits against the current [Clock] so the 24-hour window slides while Home is visible.
 */
class ObserveHomeUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val mealRepository: MealRepository,
    private val clock: Clock,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(refresh: Flow<Long> = flowOf(0L)): Flow<HomeReadModel> =
        refresh.flatMapLatest {
            val nowUtcEpochMs = clock.nowUtcEpochMs()
            val windowStartMs = nowUtcEpochMs - DAY_MS
            combine(
                glucoseRepository.observeLatestReading(),
                glucoseRepository.observeLatestManualReadings(MAX_LATEST_RECORDS.toLong()),
                combine(
                    insulinRepository.observeLatestVisibleDoses(MAX_LATEST_RECORDS.toLong()),
                    insulinRepository.observeLatestVisibleBolusDose(),
                    mealRepository.observeLatestMeals(MAX_LATEST_RECORDS.toLong()),
                ) { latestDoses, lastBolus, latestMeals -> Triple(latestDoses, lastBolus, latestMeals) },
                combine(
                    insulinRepository.observeVisibleDosesSince(windowStartMs),
                    // The meal window is half-open, so +1 keeps `now` itself inside, as for the doses.
                    mealRepository.observeMealsBetween(windowStartMs, nowUtcEpochMs + 1),
                ) { windowDoses, windowMeals -> windowDoses to windowMeals },
            ) { latestGlucose, manualGlucose, (latestDoses, lastBolus, latestMeals), (windowDoses, windowMeals) ->
                buildHomeReadModel(
                    HomeInputs(
                        latestGlucose = latestGlucose,
                        manualGlucose = manualGlucose,
                        latestDoses = latestDoses,
                        lastBolus = lastBolus,
                        latestMeals = latestMeals,
                        windowDoses = windowDoses,
                        windowMeals = windowMeals,
                    ),
                    windowStartMs..nowUtcEpochMs,
                )
            }
        }

    private fun buildHomeReadModel(inputs: HomeInputs, window: LongRange): HomeReadModel {
        val latestRecords = (
            inputs.manualGlucose.map(HomeRecord::Glucose) +
                inputs.latestDoses.map(HomeRecord::Insulin) +
                inputs.latestMeals.map(HomeRecord::Meal)
            )
            .sortedWith(
                compareByDescending<HomeRecord> { it.eventTime.utcEpochMs }
                    .thenByDescending { it.id },
            )
            .take(MAX_LATEST_RECORDS)
        val latestManualGlucose = inputs.manualGlucose.maxWithOrNull(
            compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id },
        )
        val lastMeal = inputs.latestMeals.maxWithOrNull(
            compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id },
        )
        val windowDosesInRange = inputs.windowDoses.filter {
            it.category == InsulinCategory.BOLUS && it.eventTime.utcEpochMs in window
        }
        return HomeReadModel(
            latestGlucose = inputs.latestGlucose,
            latestManualGlucose = latestManualGlucose,
            lastInsulin = inputs.lastBolus,
            lastMeal = lastMeal,
            insulinLast24h = sumDoses(windowDosesInRange.map { it.dose }),
            carbsLast24h = sumDecimals(inputs.windowMeals.mapNotNull { it.meal.carbsGrams }),
            latestRecords = latestRecords,
        )
    }

    private data class HomeInputs(
        val latestGlucose: GlucoseReading?,
        val manualGlucose: List<GlucoseReading>,
        val latestDoses: List<InsulinRecord>,
        val lastBolus: InsulinRecord?,
        val latestMeals: List<MealReading>,
        val windowDoses: List<InsulinRecord>,
        val windowMeals: List<MealReading>,
    )

    private companion object {
        const val MAX_LATEST_RECORDS = 3
        const val DAY_MS = 24L * 60 * 60 * 1_000
    }
}

private const val DECIMAL_RADIX = 10
private const val ZERO = '0'.code

// Exact decimal addition keeps 0.1 + 0.2 at 0.3 for display (docs/specs/0004-diary.md).
private fun sumDoses(doses: List<InsulinUnits>): InsulinUnits = InsulinUnits(sumDecimals(doses.map { it.units }))

private fun sumDecimals(values: List<Double>): Double {
    if (values.isEmpty()) return 0.0
    val decimals = values.map { parseDecimal(it.toString()) }
    val scale = decimals.maxOf { it.second }
    var sum = "0"
    for ((digits, decimalScale) in decimals) {
        sum = addDigits(sum, digits + "0".repeat(scale - decimalScale))
    }
    return formatDecimal(sum, scale).toDouble()
}

private fun parseDecimal(text: String): Pair<String, Int> {
    val mantissa = text.substringBefore('E').substringBefore('e')
    val exponentText = when {
        'e' in text -> text.substringAfter('e')
        'E' in text -> text.substringAfter('E')
        else -> "0"
    }
    val exponent = exponentText.toInt()
    val dot = mantissa.indexOf('.')
    val fractionLength = if (dot >= 0) mantissa.length - dot - 1 else 0
    val digits = mantissa.filter { it != '.' }.trimStart('0').ifEmpty { "0" }
    val scale = fractionLength - exponent
    return if (scale < 0) digits + "0".repeat(-scale) to 0 else digits to scale
}

private fun addDigits(left: String, right: String): String {
    val result = StringBuilder()
    var carry = 0
    var i = left.length - 1
    var j = right.length - 1
    while (i >= 0 || j >= 0 || carry > 0) {
        val a = if (i >= 0) left[i].code - ZERO else 0
        val b = if (j >= 0) right[j].code - ZERO else 0
        val total = a + b + carry
        result.append((ZERO + total % DECIMAL_RADIX).toChar())
        carry = total / DECIMAL_RADIX
        i--
        j--
    }
    return result.reverse().toString()
}

private fun formatDecimal(digits: String, scale: Int): String {
    if (scale == 0) return digits
    val whole = if (digits.length > scale) digits.dropLast(scale) else "0"
    val fraction = digits.padStart(scale, '0').takeLast(scale).trimEnd('0')
    return if (fraction.isEmpty()) whole else "$whole.$fraction"
}
