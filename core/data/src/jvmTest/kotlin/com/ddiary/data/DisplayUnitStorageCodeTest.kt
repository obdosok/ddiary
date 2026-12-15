package com.ddiary.data

import com.ddiary.domain.glucose.DisplayUnit
import kotlin.test.Test
import kotlin.test.assertEquals

class DisplayUnitStorageCodeTest {
    @Test
    fun mapsEveryDisplayUnitToItsStableStorageCode() {
        assertEquals("mg_dl", DisplayUnit.MG_DL.toStorageCode())
        assertEquals("mmol_l", DisplayUnit.MMOL_L.toStorageCode())
    }

    @Test
    fun mapsEveryStorageCodeBackToItsDisplayUnit() {
        assertEquals(DisplayUnit.MG_DL, displayUnitFromStorageCode("mg_dl"))
        assertEquals(DisplayUnit.MMOL_L, displayUnitFromStorageCode("mmol_l"))
    }

    @Test
    fun fallsBackToMgDlForAnUnknownStoredValue() {
        assertEquals(DisplayUnit.MG_DL, displayUnitFromStorageCode("unknown"))
        assertEquals(DisplayUnit.MG_DL, displayUnitFromStorageCode("MMOL_L"))
        assertEquals(DisplayUnit.MG_DL, displayUnitFromStorageCode(null))
    }
}
