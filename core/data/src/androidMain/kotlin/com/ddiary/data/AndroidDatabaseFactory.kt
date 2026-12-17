package com.ddiary.data

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.ddiary.data.db.LevelADatabase

/**
 * Builds the Level A database on the Android SQLite driver, so the Android-specific driver stays in
 * `androidMain` while composition roots own the file name and lifecycle (docs/specs/0003-core-data.md;
 * ADR 0003). Pass the application context: the driver keeps it for the database lifetime.
 */
class AndroidDatabaseFactory(private val context: Context) {
    fun create(databaseName: String = DEFAULT_DATABASE_NAME): LevelADatabase {
        val database = LevelADatabase(AndroidSqliteDriver(LevelADatabase.Schema, context, databaseName))
        MealSearchKeyBackfill(database).run()
        return database
    }

    companion object {
        const val DEFAULT_DATABASE_NAME: String = "ddiary.db"
    }
}
