package com.ddiary.diary

import com.ddiary.domain.sleep.SleepSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * In-memory [SleepRepository] with the adapter's rules: imports matched by (source, externalId),
 * soft-deleted sessions hidden, a user-deleted session never restored (a source-deleted one is),
 * a re-import replacing the stages with the new set, and session reads by overlap at both edges.
 */
internal class FakeSleepRepository : SleepRepository {
    var failure: Throwable? = null
    val importBatches = mutableListOf<List<SleepImportWrite>>()
    private val sessions = MutableStateFlow<Map<String, SleepSession>>(emptyMap())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())
    private val userDeletedIds = mutableSetOf<String>()

    override suspend fun importBatch(writes: List<SleepImportWrite>): SleepImportWriteResult {
        failure?.let { throw it }
        importBatches += writes
        var written = 0
        var ignored = 0
        for (write in writes) {
            when (write) {
                is SleepImportWrite.Session -> {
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

                is SleepImportWrite.SessionDeleted -> {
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
        return SleepImportWriteResult(written, ignored)
    }

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean {
        failure?.let { throw it }
        if (id !in sessions.value || id in deletedIds.value) return false
        deletedIds.value = deletedIds.value + id
        userDeletedIds += id
        return true
    }

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<SleepSession>> =
        combine(sessions, deletedIds) { all, deleted ->
            all.values
                .filter { it.id !in deleted && it.start.utcEpochMs <= toUtcMs && it.endUtcMs >= fromUtcMs }
                .sortedWith(compareBy<SleepSession> { it.start.utcEpochMs }.thenBy { it.id })
        }

    private fun find(source: String, externalId: String?): SleepSession? =
        sessions.value.values.firstOrNull { it.source.value == source && it.externalId == externalId }
}
