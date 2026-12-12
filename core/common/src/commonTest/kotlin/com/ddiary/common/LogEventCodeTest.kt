package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LogEventCodeTest {

    @Test
    fun acceptsTheAdrTaxonomyCodes() {
        val adrCodes = listOf(
            "ble.connection_lost",
            "nfc.pen_read_failed",
            "llm.timeout",
            "watch.request_failed",
            "storage.write_failed",
        )
        for (code in adrCodes) {
            assertEquals(code, LogEventCode(code).value)
        }
        assertEquals(LogEventCode("llm.timeout"), LogEventCode("llm.timeout"))
    }

    @Test
    fun rejectsCodesOutsideTheLowercaseDottedFormat() {
        val invalid = listOf(
            "",
            "timeout",
            "BLE.connection_lost",
            ".timeout",
            "timeout.",
            "ble..connection",
            "ble.connection lost",
            "1ble.x",
            " ble.connection_lost",
        )
        for (code in invalid) {
            assertFailsWith<IllegalArgumentException>("Expected rejection for '$code'") { LogEventCode(code) }
        }
    }
}
