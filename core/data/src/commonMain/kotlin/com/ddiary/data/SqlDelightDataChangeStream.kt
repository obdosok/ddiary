package com.ddiary.data

import app.cash.sqldelight.Query
import app.cash.sqldelight.db.SqlDriver
import com.ddiary.diary.DataChange
import com.ddiary.diary.DataChangeStream
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

/**
 * [DataChangeStream] over the SQLDelight driver's table listeners, which fire after the outermost
 * transaction commits and not on rollback, so every writer is covered (docs/specs/0003-core-data.md).
 */
class SqlDelightDataChangeStream(private val driver: SqlDriver) : DataChangeStream {
    override fun observeChanges(): Flow<DataChange> = callbackFlow {
        val registrations = TABLE_KINDS.map { (table, kind) ->
            val listener = Query.Listener { trySend(kind) }
            driver.addListener(table, listener = listener)
            table to listener
        }
        awaitClose { registrations.forEach { (table, listener) -> driver.removeListener(table, listener = listener) } }
    }.buffer(Channel.UNLIMITED)

    internal companion object {
        internal val TABLE_KINDS: List<Pair<String, DataChange>> = listOf(
            "glucose_reading" to DataChange.GLUCOSE,
            "insulin_dose" to DataChange.INSULIN,
            "meal" to DataChange.MEAL,
            "meal_component" to DataChange.MEAL,
            "meal_photo" to DataChange.MEAL,
            "user_settings" to DataChange.SETTINGS,
            "basal_schedule" to DataChange.SETTINGS,
            "insulin_catalog" to DataChange.SETTINGS,
            "injection_site" to DataChange.SETTINGS,
        )
    }
}
