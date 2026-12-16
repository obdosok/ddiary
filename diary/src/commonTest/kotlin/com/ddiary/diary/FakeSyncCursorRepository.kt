package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class FakeSyncCursorRepository : SyncCursorRepository {
    val saved = mutableListOf<SyncCursor>()
    var findFailure: Throwable? = null
    var saveFailureFor: (SyncCursor) -> Throwable? = { null }
    private val rows = MutableStateFlow<Map<SourceId, SyncCursor>>(emptyMap())

    override fun observeCursor(source: SourceId): Flow<SyncCursor?> = rows.map { it[source] }

    override suspend fun find(source: SourceId): SyncCursor? {
        findFailure?.let { throw it }
        return rows.value[source]
    }

    override suspend fun save(cursor: SyncCursor) {
        saveFailureFor(cursor)?.let { throw it }
        saved += cursor
        rows.value = rows.value + (cursor.source to cursor)
    }

    fun seed(cursor: SyncCursor) {
        rows.value = rows.value + (cursor.source to cursor)
    }
}
