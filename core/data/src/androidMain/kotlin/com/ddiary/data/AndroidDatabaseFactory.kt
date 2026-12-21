package com.ddiary.data

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.DataChangeStream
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

    /** Database and change stream over one driver: listeners only see writes made through the same driver. */
    fun createWithChangeStream(databaseName: String = DEFAULT_DATABASE_NAME): DatabaseWithChangeStream {
        val driver = AndroidSqliteDriver(LevelADatabase.Schema, context, databaseName)
        return DatabaseWithChangeStream(LevelADatabase(driver), SqlDelightDataChangeStream(driver))
    }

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
