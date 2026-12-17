package com.ddiary.diary

import com.ddiary.domain.PullBatch
import com.ddiary.domain.PullResult
import com.ddiary.domain.PullSource

internal class FakePullSource<C> : PullSource<C> {
    val requestedCursors = mutableListOf<C?>()
    var onFetch: suspend (C?) -> Unit = {}
    private val responses = ArrayDeque<Result<PullResult<C>>>()

    fun enqueuePage(batch: PullBatch<C>) {
        responses.addLast(Result.success(PullResult.Page(batch)))
    }

    fun enqueueNewInstallation() {
        responses.addLast(Result.success(PullResult.NewSourceInstallation))
    }

    fun enqueueFailure(error: Throwable) {
        responses.addLast(Result.failure(error))
    }

    override suspend fun fetchSince(cursor: C?): PullResult<C> {
        requestedCursors += cursor
        onFetch(cursor)
        check(responses.isNotEmpty()) { "No scripted PullResult left" }
        return responses.removeFirst().getOrThrow()
    }
}
