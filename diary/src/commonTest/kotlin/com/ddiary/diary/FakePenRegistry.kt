package com.ddiary.diary

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * In-memory [PenRegistry] with the adapter's filters: forgotten pens are hidden, active ones sort
 * newest read first.
 */
internal class FakePenRegistry(initial: List<RememberedPen> = emptyList()) : PenRegistry {
    var failure: Throwable? = null
    val remembered = mutableListOf<RememberedPen>()
    val insulinChanges = mutableListOf<Pair<String, String>>()
    val forgottenSerials = mutableListOf<String>()
    val markReads = mutableListOf<Pair<String, Long>>()
    private val pens = MutableStateFlow(initial.associateBy { it.serial })
    private val forgotten = MutableStateFlow<Set<String>>(emptySet())

    override fun observePens(): Flow<List<RememberedPen>> =
        combine(pens, forgotten) { all, hidden ->
            all.values
                .filter { it.serial !in hidden }
                .sortedWith(compareByDescending<RememberedPen> { it.lastReadUtcMs }.thenBy { it.serial })
        }

    override suspend fun find(serial: String): RememberedPen? {
        failure?.let { throw it }
        return pens.value[serial]?.takeIf { serial !in forgotten.value }
    }

    override suspend fun remember(pen: RememberedPen) {
        failure?.let { throw it }
        remembered += pen
        pens.value = pens.value + (pen.serial to pen)
        forgotten.value = forgotten.value - pen.serial
    }

    override suspend fun changeInsulin(serial: String, insulinId: String) {
        failure?.let { throw it }
        insulinChanges += serial to insulinId
        updateActive(serial) { it.copy(insulinId = insulinId) }
    }

    override suspend fun forget(serial: String) {
        failure?.let { throw it }
        forgottenSerials += serial
        if (serial in pens.value) forgotten.value = forgotten.value + serial
    }

    override suspend fun markRead(serial: String, utcMs: Long) {
        failure?.let { throw it }
        markReads += serial to utcMs
        updateActive(serial) { it.copy(lastReadUtcMs = utcMs) }
    }

    var counters: Map<String, Long> = emptyMap()

    override suspend fun newestStoredCounters(): Map<String, Long> {
        failure?.let { throw it }
        return counters
    }

    private fun updateActive(serial: String, change: (RememberedPen) -> RememberedPen) {
        if (serial in forgotten.value) return
        pens.value[serial]?.let { pens.value = pens.value + (serial to change(it)) }
    }
}
