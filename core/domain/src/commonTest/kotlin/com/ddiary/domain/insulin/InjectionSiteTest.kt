package com.ddiary.domain.insulin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class InjectionSiteTest {

    @Test
    fun exposesTheBuiltInSitesAsPersistedValues() {
        assertEquals("abdomen", InjectionSite.ABDOMEN.value)
        assertEquals("arm", InjectionSite.ARM.value)
        assertEquals("thigh", InjectionSite.THIGH.value)
    }

    @Test
    fun representsCustomSitesAndLipodystrophyZonesByValue() {
        assertEquals("left_abdomen_lipodystrophy", InjectionSite("left_abdomen_lipodystrophy").value)
        assertEquals(InjectionSite.ABDOMEN, InjectionSite("abdomen"))
    }

    @Test
    fun comparesByValue() {
        assertEquals(InjectionSite("upper_arm"), InjectionSite("upper_arm"))
        assertEquals(InjectionSite("upper_arm").hashCode(), InjectionSite("upper_arm").hashCode())
    }

    @Test
    fun rejectsBlankAndUntrimmedValues() {
        for (value in listOf("", "   ", "\t\n", " abdomen", "abdomen ", "abdomen\n")) {
            assertFailsWith<IllegalArgumentException>("Expected rejection of '$value'") {
                InjectionSite(value)
            }
        }
    }
}
