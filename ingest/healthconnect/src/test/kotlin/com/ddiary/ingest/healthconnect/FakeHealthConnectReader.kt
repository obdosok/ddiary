package com.ddiary.ingest.healthconnect

import com.ddiary.domain.PullBatch
import com.ddiary.domain.PullResult
import com.ddiary.domain.SourceEvent

internal const val T0 = 1_760_000_040_000L // minute-aligned
internal const val DAY = 86_400_000L

internal class FakeHealthConnectReader : HealthConnectReader {
    var accessError: Exception? = null
    var heartRate: List<HcHeartRateRecord> = emptyList()
    var steps: List<HcStepsMinute> = emptyList()
    var sessions: List<HcSession> = emptyList()
    var sleepAccessError: Exception? = null
    var sleepSessions: List<HcSleepSession> = emptyList()
    val sleepRanges = mutableListOf<Pair<Long, Long>>()
    val tokens = mutableMapOf<HcRecordType, String>()
    val changesByToken = mutableMapOf<String, HcChanges>()
    val heartRateRanges = mutableListOf<Pair<Long, Long>>()
    val stepRanges = mutableListOf<Pair<Long, Long>>()

    override suspend fun checkAccess() {
        accessError?.let { throw it }
    }

    override suspend fun checkSleepAccess() {
        sleepAccessError?.let { throw it }
    }

    override suspend fun readSleepSessions(startMs: Long, endMs: Long): List<HcSleepSession> {
        sleepRanges += startMs to endMs
        return sleepSessions.filter { it.endMs > startMs && it.startMs < endMs }
    }

    override suspend fun readHeartRate(startMs: Long, endMs: Long): List<HcHeartRateRecord> {
        heartRateRanges += startMs to endMs
        return heartRate
    }

    override suspend fun readStepMinutes(startMs: Long, endMs: Long): List<HcStepsMinute> {
        stepRanges += startMs to endMs
        return steps.filter { it.startMs in startMs until endMs }
    }

    override suspend fun readSessions(startMs: Long, endMs: Long): List<HcSession> =
        sessions.filter { it.endMs > startMs && it.startMs < endMs }

    override suspend fun changesToken(type: HcRecordType): String = tokens.getValue(type)

    override suspend fun changes(token: String): HcChanges = changesByToken.getValue(token)
}

internal fun hr(origin: String, offset: Int, vararg samples: Pair<Long, Long>) =
    HcHeartRateRecord(origin, offset, samples.map { HcHeartRateSample(it.first, it.second) })

internal fun session(id: String, startMs: Long, type: Int = 0, title: String? = null, notes: String? = null) =
    HcSession(id, startMs, 3_600, startMs + 1_800_000L, type, title, notes)

internal fun <C> PullResult<C>.batch(): PullBatch<C> = (this as PullResult.Page<C>).batch

internal inline fun <reified T : SourceEvent> List<SourceEvent>.only(): List<T> = filterIsInstance<T>()
