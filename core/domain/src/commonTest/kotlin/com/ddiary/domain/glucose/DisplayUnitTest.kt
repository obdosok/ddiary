package com.ddiary.domain.glucose

import kotlin.test.Test
import kotlin.test.assertEquals

class DisplayUnitTest {
    @Test
    fun offersExactlyMgDlAndMmolL() {
        assertEquals(listOf("MG_DL", "MMOL_L"), DisplayUnit.entries.map { it.name })
    }
}
