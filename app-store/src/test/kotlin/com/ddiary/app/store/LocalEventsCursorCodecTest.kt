package com.ddiary.app.store

import com.ddiary.diary.StoredSyncCursor
import com.ddiary.domain.DomainError
import com.ddiary.ingest.localevents.LocalEventsCursor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LocalEventsCursorCodecTest {
    private val codec = LocalEventsCursorCodec()

    @Test
    fun encodesAndDecodesTheCursorAndPinnedSourceId() {
        val cursor = LocalEventsCursor(after = 42L, pinnedSourceId = "source-1")

        val stored = codec.encode(cursor)

        assertEquals("42", stored.cursorValue)
        assertEquals("source-1", stored.pinnedSourceId)
        assertEquals(cursor, codec.decode(stored.cursorValue, stored.pinnedSourceId))
    }

    @Test
    fun rejectsNonNumericCursorValueAsCorruptStorage() {
        assertFailsWith<DomainError.Storage> { codec.decode("not-a-number", "source-1") }
        assertFailsWith<DomainError.Storage> { codec.decode("", "source-1") }
    }

    @Test
    fun rejectsMissingOrBlankPinnedSourceIdAsCorruptStorage() {
        assertFailsWith<DomainError.Storage> { codec.decode("42", null) }
        assertFailsWith<DomainError.Storage> { codec.decode("42", "") }
        assertFailsWith<DomainError.Storage> { codec.decode("42", "   ") }
    }

    @Test
    fun decodesAStoredCursorFromItsWireFields() {
        val stored = StoredSyncCursor(cursorValue = "7", pinnedSourceId = "source-2")

        assertEquals(LocalEventsCursor(after = 7L, pinnedSourceId = "source-2"), codec.decode("7", "source-2"))
        assertEquals(stored, codec.encode(LocalEventsCursor(after = 7L, pinnedSourceId = "source-2")))
    }
}
