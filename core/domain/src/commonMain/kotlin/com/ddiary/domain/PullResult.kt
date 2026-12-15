package com.ddiary.domain

/**
 * Outcome of one pull request (docs/specs/0001-core-domain.md): a page carrying a cursor, or a
 * changed source installation with no cursor. Source failures surface as typed [DomainError].
 */
sealed interface PullResult<out C> {
    data class Page<C>(val batch: PullBatch<C>) : PullResult<C>

    data object NewSourceInstallation : PullResult<Nothing>
}
