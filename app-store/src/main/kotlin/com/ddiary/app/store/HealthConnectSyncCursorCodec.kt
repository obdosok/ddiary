package com.ddiary.app.store

import com.ddiary.diary.StoredSyncCursor
import com.ddiary.diary.SyncCursorCodec
import com.ddiary.ingest.healthconnect.HealthConnectActivityCursor
import com.ddiary.ingest.healthconnect.HealthConnectCursorCodec

/** Adapts the module's string codec to `:diary`; this source pins no installation id. */
internal class HealthConnectSyncCursorCodec : SyncCursorCodec<HealthConnectActivityCursor> {
    override fun encode(cursor: HealthConnectActivityCursor): StoredSyncCursor =
        StoredSyncCursor(cursorValue = HealthConnectCursorCodec.encode(cursor), pinnedSourceId = null)

    override fun decode(cursorValue: String, pinnedSourceId: String?): HealthConnectActivityCursor =
        HealthConnectCursorCodec.decode(cursorValue)
}
