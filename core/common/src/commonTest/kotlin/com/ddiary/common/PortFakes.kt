package com.ddiary.common

internal class FakeClock(var epochMs: Long, var offsetSeconds: Int) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = offsetSeconds
}

/** One offset change at [transitionEpochMs], enough to model a DST switch or a trip. */
internal class FakeLocalOffsetResolver(
    private val transitionEpochMs: Long,
    private val offsetBefore: Int,
    private val offsetFrom: Int,
) : LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int =
        if (utcEpochMs < transitionEpochMs) offsetBefore else offsetFrom
}

internal class SequentialIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "id-${++issued}"
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}
