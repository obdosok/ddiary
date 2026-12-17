package com.ddiary.diary

/**
 * Translates an adapter's cursor type to and from the stored `sync_cursor` string fields, so
 * `:diary` does not depend on any adapter's cursor type (docs/specs/0004-diary.md).
 */
interface SyncCursorCodec<C> {
    fun decode(cursorValue: String, pinnedSourceId: String?): C

    fun encode(cursor: C): StoredSyncCursor
}
