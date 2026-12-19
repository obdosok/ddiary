package com.ddiary.cgmdirect

import com.ddiary.common.Clock

internal class TestClock(var nowMs: Long = 1_000_000L) : Clock {
    override fun nowUtcEpochMs(): Long = nowMs

    override fun currentUtcOffsetSeconds(): Int = 0
}
