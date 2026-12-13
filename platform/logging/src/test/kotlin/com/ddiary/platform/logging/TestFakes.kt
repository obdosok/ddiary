package com.ddiary.platform.logging

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator

internal class FakeClock(var epochMs: Long) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal class FakeIdGenerator(private var next: Int = 1) : IdGenerator {
    override fun nextId(): String = "trace-${next++}"
}
