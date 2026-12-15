package com.ddiary.data

import com.ddiary.domain.glucose.DisplayUnit

/**
 * Maps [DisplayUnit] to its stable `user_settings.display_unit` storage code
 * (docs/specs/0003-core-data.md item 8); the Kotlin enum name is never persisted.
 */
internal fun DisplayUnit.toStorageCode(): String = when (this) {
    DisplayUnit.MG_DL -> "mg_dl"
    DisplayUnit.MMOL_L -> "mmol_l"
}

/**
 * Maps a stored `user_settings.display_unit` code to [DisplayUnit]
 * (docs/specs/0003-core-data.md item 8). An unknown stored value falls back to the default
 * [DisplayUnit.MG_DL] instead of throwing; with the table CHECK it can only come from a corrupted
 * database file.
 */
internal fun displayUnitFromStorageCode(code: String?): DisplayUnit = when (code) {
    "mg_dl" -> DisplayUnit.MG_DL
    "mmol_l" -> DisplayUnit.MMOL_L
    else -> DisplayUnit.MG_DL
}
