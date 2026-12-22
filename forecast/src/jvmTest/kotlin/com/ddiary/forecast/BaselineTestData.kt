package com.ddiary.forecast

import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.model.BolusDose
import com.ddiary.model.DefaultInsulinCurves
import com.ddiary.model.InsulinActionCurve
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelVersion
import com.ddiary.model.ParameterOrigin
import com.ddiary.model.ParameterValue
import com.ddiary.model.TimedMeal

internal const val TEST_ISF = 40.0
internal const val TEST_CARB_FACTOR = 3.0
internal val novorapid: InsulinActionCurve = DefaultInsulinCurves.forCatalogId("novorapid", InsulinCategory.BOLUS)

internal fun parameter(value: Double, id: String) =
    ParameterValue(value, ParameterOrigin.MANUAL, ModelVersion(id, 1))

internal fun baselineSnapshot(
    doses: List<BolusDose> = emptyList(),
    isf: Double? = TEST_ISF,
    carbFactor: Double? = TEST_CARB_FACTOR,
    curve: InsulinActionCurve = novorapid,
) = ModelSnapshot(
    NOW_MS,
    ModelParameterSet(isf?.let { parameter(it, "isf-test") }, carbFactor?.let { parameter(it, "kcarb-test") }),
    { curve },
    doses,
    0.0,
    0.0,
)

internal fun flatReadings(mgDl: Double = 120.0, spanMinutes: Int = 60, stepMinutes: Int = 5) =
    (-spanMinutes..0 step stepMinutes).map { ForecastReading(NOW_MS + it * MINUTE_MS, mgDl) }

internal fun baselineContext(
    readings: List<ForecastReading> = flatReadings(),
    snapshot: ModelSnapshot = baselineSnapshot(),
    meals: List<TimedMeal> = emptyList(),
    hypotheticalDoses: List<HypotheticalDose> = emptyList(),
    horizonMinutes: Int = 240,
) = ForecastContext(NOW_MS, readings, snapshot.withMeals(meals), hypotheticalDoses, horizonMinutes)
