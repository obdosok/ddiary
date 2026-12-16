package com.ddiary.ingest.localevents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LocalEventsCursorTest {

    @Test
    fun rejectsBlankPinnedSourceIdWithStaticMessage() {
        for (blank in listOf("", "   ", "\t\n")) {
            val error = assertFailsWith<IllegalArgumentException> {
                LocalEventsCursor(after = 0, pinnedSourceId = blank)
            }

            assertEquals("pinnedSourceId must not be blank", error.message)
        }
    }
}
