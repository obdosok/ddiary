package com.ddiary.ui.screen.composer

import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory

/**
 * Values the sheet opened with, so a discard prompt follows any difference from them
 * (docs/specs/ui/0013-home-and-app-shell.md section 4). The insulin id stays `null` until the
 * default insulin of the type has loaded.
 */
data class InsulinFormOpening(
    val category: InsulinCategory = InsulinCategory.BOLUS,
    val insulinId: String? = null,
    val doseText: String = "",
    val site: InjectionSite? = null,
    val side: InjectionSide? = null,
    val isAirShot: Boolean = false,
)
