package com.ddiary.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SourceIdTest {

    @Test
    fun exposesTheFixedPersistedValuesOfKnownSources() {
        val known = listOf(
            SourceId.MANUAL,
            SourceId.LOCAL_COMPANION,
            SourceId.HEALTH_CONNECT,
            SourceId.NIGHTSCOUT,
            SourceId.XDRIP,
            SourceId.NFC_PEN,
            SourceId.CGM_DIRECT,
        )

        assertEquals(
            listOf("manual", "local_companion", "health_connect", "nightscout", "xdrip", "nfc", "cgm_direct"),
            known.map { it.value },
        )
    }

    @Test
    fun representsNewSourcesByValue() {
        assertEquals("new_meter", SourceId("new_meter").value)
        assertEquals(SourceId.MANUAL, SourceId("manual"))
    }

    @Test
    fun rejectsBlankAndUntrimmedValues() {
        for (value in listOf("", "   ", "\t\n", " manual", "manual ", "manual\n")) {
            assertFailsWith<IllegalArgumentException>("Expected rejection of '$value'") {
                SourceId(value)
            }
        }
    }
}
