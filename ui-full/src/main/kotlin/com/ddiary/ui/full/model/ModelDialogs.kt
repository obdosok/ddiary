package com.ddiary.ui.full.model

import com.ddiary.domain.glucose.DisplayUnit

/** What saving a dialog does: refuse with field messages, or write through the port. */
internal sealed interface DialogCheck {
    data class Invalid(val error: ModelFieldError?, val durationError: ModelFieldError?) : DialogCheck

    data class Write(val store: suspend (ModelParametersPort) -> Unit) : DialogCheck
}

/** Opening, validating and clearing the dialogs of UI spec 0019 section 4; no state of its own. */
internal class ModelDialogs(private val input: ModelInput) {
    fun open(target: ModelDialogTarget, unit: DisplayUnit, model: ModelParametersModel): ModelDialogState? =
        when (target) {
            ModelDialogTarget.Weight ->
                ModelDialogState(target, unit, text = model.bodyWeightKg?.let(input::weightText).orEmpty())
            ModelDialogTarget.Isf -> converted(target, unit, model.isf, ConvertedKind.ISF)
            ModelDialogTarget.CarbFactor -> converted(target, unit, model.carbFactor, ConvertedKind.CARB_FACTOR)
            is ModelDialogTarget.Emptying -> {
                val row = emptyingRow(model, target.kind)
                val text = if (row.origin == ModelOrigin.MANUAL) input.minutes(row.value).toString() else ""
                ModelDialogState(target, unit, text = text)
            }
            is ModelDialogTarget.Timing -> model.timings.firstOrNull { it.insulinId == target.insulinId }?.let { row ->
                ModelDialogState(
                    target = target,
                    unit = unit,
                    text = input.minutes(row.peakMinutes).toString(),
                    durationText = input.minutes(row.durationMinutes).toString(),
                )
            }
        }

    /** Only a manual value is typed back in; a default leaves the field empty (empty clears the manual value). */
    private fun converted(
        target: ModelDialogTarget,
        unit: DisplayUnit,
        value: ResolvedValue?,
        kind: ConvertedKind,
    ): ModelDialogState {
        val manual = value?.takeIf { it.origin == ModelOrigin.MANUAL }
        val text = manual?.let { input.convertedText(it.mgDl, unit, kind) }.orEmpty()
        return ModelDialogState(target, unit, text = text, openingText = text, openingMgDl = manual?.mgDl)
    }

    fun check(dialog: ModelDialogState): DialogCheck = when (val target = dialog.target) {
        ModelDialogTarget.Weight -> when (val entry = input.weight(dialog.text)) {
            is Entry.Valid -> DialogCheck.Write { it.setBodyWeight(entry.value) }
            is Entry.Invalid -> DialogCheck.Invalid(entry.error, null)
        }
        ModelDialogTarget.Isf -> checkConverted(dialog) { port, mgDl -> port.setManualIsf(mgDl) }
        ModelDialogTarget.CarbFactor -> checkConverted(dialog) { port, mgDl -> port.setManualCarbFactor(mgDl) }
        is ModelDialogTarget.Emptying -> when (val entry = input.emptying(target.kind, dialog.text)) {
            is Entry.Valid -> DialogCheck.Write { emptyingSetter(target.kind)(it, entry.value) }
            is Entry.Invalid -> DialogCheck.Invalid(entry.error, null)
        }
        is ModelDialogTarget.Timing -> when (val entry = input.timing(dialog.text, dialog.durationText)) {
            is TimingEntry.Valid -> DialogCheck.Write {
                it.setManualTiming(target.insulinId, entry.peakMinutes.toDouble(), entry.durationMinutes.toDouble())
            }
            is TimingEntry.Invalid -> DialogCheck.Invalid(entry.peakError, entry.durationError)
        }
    }

    private fun checkConverted(
        dialog: ModelDialogState,
        store: suspend (ModelParametersPort, Double?) -> Unit,
    ): DialogCheck = when (val entry = input.converted(dialog.text, dialog.unit)) {
        is Entry.Valid -> {
            val unchanged = dialog.text == dialog.openingText && dialog.openingMgDl != null
            DialogCheck.Write { store(it, if (unchanged) dialog.openingMgDl else entry.value) }
        }
        is Entry.Invalid -> DialogCheck.Invalid(entry.error, null)
    }

    /** "Clear" of the weight, "Use default" of the others. */
    fun clear(target: ModelDialogTarget): suspend (ModelParametersPort) -> Unit = when (target) {
        ModelDialogTarget.Weight -> { port -> port.setBodyWeight(null) }
        ModelDialogTarget.Isf -> { port -> port.setManualIsf(null) }
        ModelDialogTarget.CarbFactor -> { port -> port.setManualCarbFactor(null) }
        is ModelDialogTarget.Emptying -> { port -> emptyingSetter(target.kind)(port, null) }
        is ModelDialogTarget.Timing -> { port -> port.clearManualTiming(target.insulinId) }
    }

    private fun emptyingSetter(kind: EmptyingKind): suspend (ModelParametersPort, Double?) -> Unit = when (kind) {
        EmptyingKind.SOLID_RATE -> { port, value -> port.setManualSolidRate(value) }
        EmptyingKind.LIQUID_RATE -> { port, value -> port.setManualLiquidRate(value) }
        EmptyingKind.SOLID_LAG -> { port, value -> port.setManualSolidLag(value) }
    }
}

/** The row of [kind] in [model]. */
internal fun emptyingRow(model: ModelParametersModel, kind: EmptyingKind): CoefficientRow = when (kind) {
    EmptyingKind.SOLID_RATE -> model.solidRate
    EmptyingKind.LIQUID_RATE -> model.liquidRate
    EmptyingKind.SOLID_LAG -> model.solidLag
}
