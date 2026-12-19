package com.ddiary.dataf

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.ddiary.dataf.db.LevelFDatabase

/**
 * Builds the Level F database on the Android SQLite driver in its own file, separate from Level A
 * (docs/specs/0009-data-f.md; ADR 0003). Pass the application context: the driver keeps it.
 */
class AndroidLevelFDatabaseFactory(private val context: Context) {
    fun create(databaseName: String = DEFAULT_DATABASE_NAME): LevelFDatabase =
        LevelFDatabase(AndroidSqliteDriver(LevelFDatabase.Schema, context, databaseName))

    companion object {
        const val DEFAULT_DATABASE_NAME: String = "ddiary-f.db"
    }
}
