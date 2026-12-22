package com.ddiary.app.store

import com.ddiary.diary.StoredSyncCursor
import com.ddiary.diary.SyncCursorCodec
import com.ddiary.ingest.healthconnect.HealthConnectSleepCursor
import com.ddiary.ingest.healthconnect.HealthConnectSleepCursorCodec

internal class HealthConnectSleepSyncCursorCodec : SyncCursorCodec<HealthConnectSleepCursor> {
    override fun encode(cursor: HealthConnectSleepCursor): StoredSyncCursor =
        StoredSyncCursor(cursorValue = HealthConnectSleepCursorCodec.encode(cursor), pinnedSourceId = null)

    override fun decode(cursorValue: String, pinnedSourceId: String?): HealthConnectSleepCursor =
        HealthConnectSleepCursorCodec.decode(cursorValue)
}
