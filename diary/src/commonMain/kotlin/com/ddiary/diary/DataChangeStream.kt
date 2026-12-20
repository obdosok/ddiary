package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/** Port for `full`-only consumers that re-read through the existing ports after a signal (ADR 0007). */
interface DataChangeStream {
    /** Hot per-collector signal: emits after each committed write of a kind, possibly more than once per commit. */
    fun observeChanges(): Flow<DataChange>
}
