package com.ddiary.model

import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.dataf.ManualInsulinTiming
import com.ddiary.dataf.ModelProfile
import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

internal class RecordingLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}

internal class CountingIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "trace-${++issued}"
}

private fun <T> flowOrFailure(failure: Throwable?, value: () -> T): Flow<T> =
    if (failure == null) flowOf(value()) else flow { throw failure }

internal class FakeInsulinRange : InsulinRangeReadRepository {
    var records: List<InsulinRecord> = emptyList()
    var failure: Throwable? = null
    val requests = mutableListOf<LongRange>()

    override fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>> {
        requests += fromUtcEpochMs until toUtcEpochMs
        val window = fromUtcEpochMs until toUtcEpochMs
        return flowOrFailure(failure) { records.filter { it.eventTime.utcEpochMs in window } }
    }
}

/** The glucose range read of `:diary`, as the one-function port the snapshot service takes. */
internal class FakeGlucose {
    var readings: List<GlucoseReading> = emptyList()
    var failure: Throwable? = null
    val requests = mutableListOf<LongRange>()

    fun between(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>> {
        requests += fromUtcEpochMs until toUtcEpochMs
        val window = fromUtcEpochMs until toUtcEpochMs
        return flowOrFailure(failure) { readings.filter { it.eventTime.utcEpochMs in window } }
    }
}

internal class FakeMeals : MealRepository {
    var readings: List<MealReading> = emptyList()
    var failure: Throwable? = null
    val requests = mutableListOf<LongRange>()

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> {
        requests += fromUtcEpochMs until toUtcEpochMs
        val window = fromUtcEpochMs until toUtcEpochMs
        return flowOrFailure(failure) { readings.filter { it.eventTime.utcEpochMs in window } }
    }

    override suspend fun importBatch(writes: List<MealImportWrite>) = MealImportWriteResult(0, 0)

    override suspend fun insertManual(reading: MealReading) = Unit

    override suspend fun findActiveById(id: String): MealReading? = null

    override suspend fun update(reading: MealReading): Boolean = false

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> = flowOf(false)

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> = flowOf(emptyList())

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> = emptyList()

    override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> = emptyList()

    override fun observeMealsMatching(query: String): Flow<List<MealReading>> = flowOf(emptyList())

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

    override suspend fun restore(id: String): Boolean = false
}

internal class FakeProfile : ModelProfileRepository {
    var profile = ModelProfile(null, null, null, null)
    var timings: List<ManualInsulinTiming> = emptyList()
    var profileFailure: Throwable? = null
    var timingsFailure: Throwable? = null

    override fun observe(): Flow<ModelProfile> = flowOrFailure(profileFailure) { profile }

    override suspend fun setBodyWeight(kg: Double?) = Unit

    override suspend fun setManualIsf(mgDlPerU: Double?) = Unit

    override suspend fun setManualCarbFactor(mgDlPerG: Double?) = Unit

    override suspend fun setManualPoolKcalPerHour(kcalPerHour: Double?) = Unit

    override suspend fun setManualLiquidKcalPerHour(kcalPerHour: Double?) = Unit

    override suspend fun setManualSolidLagMinutes(minutes: Double?) = Unit

    override fun observeManualTimings(): Flow<List<ManualInsulinTiming>> = flowOrFailure(timingsFailure) { timings }

    override suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double) = Unit

    override suspend fun clearManualTiming(insulinId: String) = Unit
}

internal fun insulinRecord(
    timeMs: Long,
    units: Double,
    insulinId: String = "novorapid",
    category: InsulinCategory = InsulinCategory.BOLUS,
    isAirShot: Boolean = false,
) = InsulinRecord(
    id = "i-$timeMs-$insulinId-$units-$isAirShot",
    insulinId = insulinId,
    category = category,
    dose = InsulinUnits(units),
    eventTime = EventTime(timeMs, 0),
    injectionSite = null,
    injectionSide = null,
    isAirShot = isAirShot,
    source = SourceId.MANUAL,
    externalId = null,
    updatedAtMs = timeMs,
)

internal fun mealReading(timeMs: Long, carbsGrams: Double?) =
    mealReading(timeMs, MealRecord(text = "meal", components = emptyList(), reportedCarbsGrams = carbsGrams))

internal fun mealReading(timeMs: Long, meal: MealRecord) = MealReading(
    id = "m-$timeMs",
    meal = meal,
    eventTime = EventTime(timeMs, 0),
    externalId = null,
    updatedAtMs = timeMs,
)

internal fun glucoseReading(
    timeMs: Long,
    mgDl: Double,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    source: SourceId = SourceId.CGM_DIRECT,
) = GlucoseReading(
    id = "g-$timeMs-$mgDl-$status",
    value = GlucoseValue.fromMgDl(mgDl),
    status = status,
    eventTime = EventTime(timeMs, 0),
    source = source,
    externalId = null,
    updatedAtMs = timeMs,
)
