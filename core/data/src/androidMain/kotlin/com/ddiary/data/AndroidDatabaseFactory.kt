package com.ddiary.data

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.ddiary.data.db.LevelADatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Builds the Level A database on the Android SQLite driver, so the Android-specific driver stays in
 * `androidMain` while composition roots own the file name and lifecycle (docs/specs/0003-core-data.md;
 * ADR 0003). Pass the application context: the driver keeps it for the database lifetime.
 */
class AndroidDatabaseFactory(private val context: Context) {
    fun create(databaseName: String = DEFAULT_DATABASE_NAME): LevelADatabase =
        LevelADatabase(AndroidSqliteDriver(LevelADatabase.Schema, context, databaseName))

    /** Composition roots launch this once on their background I/O scope after [create]. */
    suspend fun backfillMealSearchKeys(
        database: LevelADatabase,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        MealSearchKeyBackfill(database, ioDispatcher).run()
    }

    companion object {
        const val DEFAULT_DATABASE_NAME: String = "ddiary.db"
    }
}
