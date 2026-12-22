package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.dataf.ManualInsulinTiming
import com.ddiary.dataf.ModelProfile
import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.model.DefaultInsulinCurves
import com.ddiary.model.ExponentialInsulinCurve
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelSnapshotService
import com.ddiary.model.ParameterOrigin
import com.ddiary.model.ParameterValue
import com.ddiary.ui.full.model.CoefficientRow
import com.ddiary.ui.full.model.ModelOrigin
import com.ddiary.ui.full.model.ModelParametersModel
import com.ddiary.ui.full.model.ModelParametersPort
import com.ddiary.ui.full.model.ResolvedValue
import com.ddiary.ui.full.model.TimingRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * The model parameters screen over the Level F profile and [ModelSnapshotService] (UI spec 0019). The model
 * is rebuilt whenever the profile, the manual timings or the insulin catalog emit; a failed read fails the flow.
 */
internal class LiveModelParametersPort(
    private val profile: ModelProfileRepository,
    private val snapshots: ModelSnapshotService,
    catalog: InsulinCatalogRepository,
    private val clock: Clock,
    private val offsets: LocalOffsetResolver,
) : ModelParametersPort {
    override val model: Flow<ModelParametersModel> =
        combine(
            profile.observe(),
            profile.observeManualTimings(),
            catalog.observeEntries(),
            ::Inputs,
        ).map { inputs ->
            val now = clock.nowUtcEpochMs()
            build(inputs, snapshots.snapshotAt(now, offsets.offsetSecondsAt(now)))
        }

    override suspend fun setBodyWeight(kg: Double?) = profile.setBodyWeight(kg)

    override suspend fun setManualIsf(mgDlPerU: Double?) = profile.setManualIsf(mgDlPerU)

    override suspend fun setManualCarbFactor(mgDlPerG: Double?) = profile.setManualCarbFactor(mgDlPerG)

    override suspend fun setManualSolidRate(kcalPerHour: Double?) = profile.setManualPoolKcalPerHour(kcalPerHour)

    override suspend fun setManualLiquidRate(kcalPerHour: Double?) = profile.setManualLiquidKcalPerHour(kcalPerHour)

    override suspend fun setManualSolidLag(minutes: Double?) = profile.setManualSolidLagMinutes(minutes)

    override suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double) =
        profile.setManualTiming(insulinId, peakMinutes, durationMinutes)

    override suspend fun clearManualTiming(insulinId: String) = profile.clearManualTiming(insulinId)

    private class Inputs(
        val stored: ModelProfile,
        val timings: List<ManualInsulinTiming>,
        val entries: List<InsulinCatalogEntry>,
    )

    private fun build(inputs: Inputs, snapshot: ModelSnapshot): ModelParametersModel {
        val emptying = snapshot.parameters.gastricEmptying
        val emptyingDefaults = snapshot.defaults.gastricEmptying
        return ModelParametersModel(
            bodyWeightKg = inputs.stored.bodyWeightKg,
            isf = snapshot.parameters.isf?.resolved(),
            isfDefaultMgDl = snapshot.defaults.isf?.value,
            carbFactor = snapshot.parameters.carbFactor?.resolved(),
            carbFactorDefaultMgDl = snapshot.defaults.carbFactor?.value,
            timings = timingRows(inputs),
            solidRate = emptying.poolKcalPerHour.row(emptyingDefaults.poolKcalPerHour),
            liquidRate = emptying.liquidKcalPerHour.row(emptyingDefaults.liquidKcalPerHour),
            solidLag = emptying.lagMinutes.row(emptyingDefaults.lagMinutes),
        )
    }

    /** Bolus insulins of the catalog; a hidden one stays while it has a manual timing (UI spec 0019 section 2). */
    private fun timingRows(inputs: Inputs): List<TimingRow> {
        val manual = inputs.timings.associateBy { it.insulinId }
        return inputs.entries
            .filter { it.category == InsulinCategory.BOLUS && (!it.isHidden || it.id in manual) }
            .map { entry ->
                val default = defaultCurve(entry.id)
                val timing = manual[entry.id]
                TimingRow(
                    insulinId = entry.id,
                    name = entry.name,
                    peakMinutes = timing?.peakMinutes ?: default.peakMinutes,
                    durationMinutes = timing?.durationMinutes ?: default.durationMinutes,
                    defaultPeakMinutes = default.peakMinutes,
                    defaultDurationMinutes = default.durationMinutes,
                    origin = if (timing != null) ModelOrigin.MANUAL else ModelOrigin.DEFAULT,
                )
            }
    }
}

private fun defaultCurve(insulinId: String) =
    DefaultInsulinCurves.forCatalogId(insulinId, InsulinCategory.BOLUS) as ExponentialInsulinCurve

private fun ParameterValue<Double>.row(default: ParameterValue<Double>) = CoefficientRow(
    value = value,
    defaultValue = default.value,
    origin = if (origin == ParameterOrigin.MANUAL) ModelOrigin.MANUAL else ModelOrigin.DEFAULT,
)

private fun ParameterValue<Double>.resolved() = ResolvedValue(
    mgDl = value,
    origin = if (origin == ParameterOrigin.MANUAL) ModelOrigin.MANUAL else ModelOrigin.DEFAULT,
)
