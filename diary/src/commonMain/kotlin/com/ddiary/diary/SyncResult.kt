package com.ddiary.diary

/**
 * Outcome of one `SyncSourceUseCase` attempt: all pages synced with summed counts, a changed
 * source installation awaiting confirmation, a network/unavailable failure, or any other domain
 * failure (docs/specs/0004-diary.md).
 */
sealed interface SyncResult {
    data class Synced(
        val pages: Int,
        val written: Int,
        val ignored: Int,
        val skipped: Int,
        val unmatchedProduct: Int,
    ) : SyncResult

    data object NewSourceInstallation : SyncResult

    data object Unreachable : SyncResult

    data object Failed : SyncResult
}
