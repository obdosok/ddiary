package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals

class SeverityTest {

    @Test
    fun severityIsExactlyDebugInfoWarnErrorInAscendingOrder() {
        assertEquals(listOf("DEBUG", "INFO", "WARN", "ERROR"), Severity.entries.map { it.name })
    }
}
