package com.ddiary.diary

import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * In-memory [ActivityRepository] with the adapter's rules: samples keyed by (source, metric, minute),
 * soft-deleted sessions hidden, imports matched by (source, externalId) and never restoring a
 * user-deleted session (a source-deleted one is restored), sample reads inclusive of both edges and session
 * reads by overlap.
 */
internal class FakeActivityRepository : ActivityRepository {
    var failure: Throwable? = null
    val importBatches = mutableListOf<List<ActivityImportWrite>>()
    val updatedAt = mutableMapOf<String, Long>()
    private val samples = MutableStateFlow<Map<Triple<String, ActivityMetric, Long>, ActivitySample>>(emptyMap())
    private val sessions = MutableStateFlow<Map<String, ActivitySession>>(emptyMap())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())
    private val userDeletedIds = mutableSetOf<String>()

    override suspend fun saveSession(session: ActivitySession, updatedAtMs: Long) {
        failure?.let { throw it }
        sessions.value = sessions.value + (session.id to session)
        updatedAt[session.id] = updatedAtMs
    }

    override suspend fun findActiveById(id: String): ActivitySession? {
        failure?.let { throw it }
        return sessions.value[id]?.takeIf { id !in deletedIds.value }
    }

    override suspend fun updateSession(session: ActivitySession, updatedAtMs: Long) {
        failure?.let { throw it }
        if (session.id in sessions.value && session.id !in deletedIds.value) {
            sessions.value = sessions.value + (session.id to session)
            updatedAt[session.id] = updatedAtMs
        }
    }

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean {
        failure?.let { throw it }
        if (id !in sessions.value || id in deletedIds.value) return false
        deletedIds.value = deletedIds.value + id
        userDeletedIds += id
        return true
    }

    override suspend fun restoreSession(id: String): Boolean {
        failure?.let { throw it }
        if (id !in userDeletedIds || id !in deletedIds.value) return false
        deletedIds.value = deletedIds.value - id
        userDeletedIds -= id
        return true
    }

    override suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult {
        failure?.let { throw it }
        importBatches += writes
        var written = 0
        var ignored = 0
        for (write in writes) {
            when (write) {
                is ActivityImportWrite.Sample -> {
                    upsert(write.sample)
                    written++
                }

                is ActivityImportWrite.Session -> {
                    val existing = find(write.session.source.value, write.session.externalId)
                    when {
                        existing == null -> {
                            sessions.value = sessions.value + (write.session.id to write.session)
                            written++
                        }

                        existing.id in userDeletedIds -> ignored++
                        else -> {
                            sessions.value = sessions.value + (existing.id to write.session.copy(id = existing.id))
                            deletedIds.value = deletedIds.value - existing.id
                            written++
                        }
                    }
                }

                is ActivityImportWrite.SessionDeleted -> {
                    val existing = find(write.source.value, write.externalId)
                    if (existing == null || existing.id in deletedIds.value) {
                        ignored++
                    } else {
                        deletedIds.value = deletedIds.value + existing.id
                        written++
                    }
                }
            }
        }
        return ActivityImportWriteResult(written, ignored)
    }

    override fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>> =
        samples.map { all ->
            all.values
                .filter { it.minuteStart.utcEpochMs in fromUtcMs..toUtcMs }
                .sortedWith(compareBy<ActivitySample> { it.minuteStart.utcEpochMs }.thenBy { it.metric.code })
        }

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>> =
        combine(sessions, deletedIds) { all, deleted ->
            all.values
                .filter { it.id !in deleted && it.start.utcEpochMs <= toUtcMs && it.endUtcMs >= fromUtcMs }
                .sortedWith(compareBy<ActivitySession> { it.start.utcEpochMs }.thenBy { it.id })
        }

    private fun find(source: String, externalId: String?): ActivitySession? =
        sessions.value.values.firstOrNull { it.source.value == source && it.externalId == externalId }

    private fun upsert(sample: ActivitySample) {
        val key = Triple(sample.source.value, sample.metric, sample.minuteStart.utcEpochMs)
        samples.value = samples.value + (key to sample)
    }
}
