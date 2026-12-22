package com.ddiary.ui.full.model

import kotlinx.coroutines.flow.Flow

/** What the model parameters screen needs from the stack; the live adapter is in `:app-full`, tests use a fake. */
interface ModelParametersPort {
    /** The resolved parameters; emits again on every change and fails when they cannot be read. */
    val model: Flow<ModelParametersModel>

    /** Sets the body weight in kg; null clears it. Every setter throws when it cannot store. */
    suspend fun setBodyWeight(kg: Double?)

    /** Sets the manual ISF in mg/dL per unit; null clears it. */
    suspend fun setManualIsf(mgDlPerU: Double?)

    /** Sets the manual carb factor in mg/dL per gram; null clears it. */
    suspend fun setManualCarbFactor(mgDlPerG: Double?)

    /** Sets the manual solid stomach emptying rate in kcal per hour; null clears it. */
    suspend fun setManualSolidRate(kcalPerHour: Double?)

    /** Sets the manual liquid stomach emptying rate in kcal per hour; null clears it. */
    suspend fun setManualLiquidRate(kcalPerHour: Double?)

    /** Sets the manual solid start delay in minutes; null clears it. */
    suspend fun setManualSolidLag(minutes: Double?)

    suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double)

    suspend fun clearManualTiming(insulinId: String)
}
