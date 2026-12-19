package com.ddiary.dataf

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/** Runs [block], rethrowing cancellation and errors, and wrapping any other failure once. */
internal inline fun <T> storageCall(block: () -> T): T =
    runCatching(block).getOrElse { error ->
        when (error) {
            is CancellationException, is Error, is LevelFStorageException -> throw error
            else -> throw LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE, error)
        }
    }

internal fun <T> Flow<T>.wrapStorageFailures(): Flow<T> =
    catch { error ->
        when (error) {
            is CancellationException, is Error, is LevelFStorageException -> throw error
            else -> throw LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE, error)
        }
    }
