package com.ddiary.data

import com.ddiary.data.db.Llm_request
import com.ddiary.data.db.LevelADatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [RequestCacheRepository] on the injected I/O dispatcher (ADR 0007). The insert
 * and the trim to the newest [RequestCacheRepository.MAX_ENTRIES] rows share one transaction; the unique
 * `request_hash` index makes a repeated hash replace its row.
 */
class SqlDelightRequestCacheRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : RequestCacheRepository {
    private val queries = database.llmRequestQueries

    override suspend fun insert(entry: RequestCacheEntry): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insertOrReplace(
                created_at_ms = entry.createdAtMs,
                request_hash = entry.requestHash,
                mode = entry.mode,
                input_text = entry.inputText,
                photo_file_ref = entry.photoFileRef,
                response_json = entry.responseJson,
                provider_host = entry.providerHost,
                model = entry.model,
                saved_meal_id = entry.savedMealId,
            )
            queries.trimToNewest(keep = RequestCacheRepository.MAX_ENTRIES)
        }
    }

    override suspend fun findByHash(requestHash: String): RequestCacheEntry? = withContext(ioDispatcher) {
        queries.selectByHash(requestHash).executeAsOneOrNull()?.toEntry()
    }

    override suspend fun latestUnsavedSince(sinceMs: Long): RequestCacheEntry? = withContext(ioDispatcher) {
        queries.selectLatestUnsavedSince(sinceMs).executeAsOneOrNull()?.toEntry()
    }

    override suspend fun markSaved(requestHash: String, mealId: String): Unit = withContext(ioDispatcher) {
        queries.markSaved(meal_id = mealId, request_hash = requestHash)
    }

    private fun Llm_request.toEntry() = RequestCacheEntry(
        createdAtMs = created_at_ms,
        requestHash = request_hash,
        mode = mode,
        inputText = input_text,
        photoFileRef = photo_file_ref,
        responseJson = response_json,
        providerHost = provider_host,
        model = model,
        savedMealId = saved_meal_id,
    )
}
