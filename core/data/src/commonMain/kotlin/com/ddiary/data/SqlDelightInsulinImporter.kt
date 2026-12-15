package com.ddiary.data

import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.InsulinImportRepository
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinImportWriteResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Applies a whole insulin import batch in one transaction on the injected I/O dispatcher
 * (docs/specs/0003-core-data.md; D135).
 */
internal class SqlDelightInsulinImporter(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : InsulinImportRepository {
    private val importWriter = InsulinImportWriter(database.insulinDoseQueries)

    override suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult =
        withContext(ioDispatcher) {
            var written = 0
            var ignored = 0
            database.transaction {
                for (write in writes) {
                    if (importWriter.apply(write)) written++ else ignored++
                }
            }
            InsulinImportWriteResult(written = written, ignored = ignored)
        }
}
