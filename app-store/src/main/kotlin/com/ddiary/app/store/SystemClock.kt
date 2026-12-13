package com.ddiary.app.store

import com.ddiary.common.Clock
import java.time.Instant
import java.time.ZoneId

internal class SystemClock : Clock {
    override fun nowUtcEpochMs(): Long = System.currentTimeMillis()

    override fun currentUtcOffsetSeconds(): Int =
        ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(nowUtcEpochMs())).totalSeconds
}
