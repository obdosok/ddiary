package com.ddiary.app.store

import com.ddiary.diary.StoredSyncCursor
import com.ddiary.diary.SyncCursorCodec
import com.ddiary.domain.DomainError
import com.ddiary.ingest.localevents.LocalEventsCursor

internal class LocalEventsCursorCodec : SyncCursorCodec<LocalEventsCursor> {
    override fun encode(cursor: LocalEventsCursor): StoredSyncCursor = StoredSyncCursor(
        cursorValue = cursor.after.toString(),
        pinnedSourceId = cursor.pinnedSourceId,
    )

    override fun decode(cursorValue: String, pinnedSourceId: String?): LocalEventsCursor {
        val after = cursorValue.toLongOrNull() ?: corrupt()
        val pinned = pinnedSourceId?.takeIf { it.isNotBlank() } ?: corrupt()
        return LocalEventsCursor(after = after, pinnedSourceId = pinned)
    }

    private fun corrupt(): Nothing = throw DomainError.Storage(IllegalStateException("corrupt sync cursor"))
}
