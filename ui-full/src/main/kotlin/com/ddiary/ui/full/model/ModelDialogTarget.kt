package com.ddiary.ui.full.model

/** What a dialog edits. */
sealed interface ModelDialogTarget {
    data object Weight : ModelDialogTarget

    data object Isf : ModelDialogTarget

    data object CarbFactor : ModelDialogTarget

    data class Emptying(val kind: EmptyingKind) : ModelDialogTarget

    data class Timing(val insulinId: String) : ModelDialogTarget
}
