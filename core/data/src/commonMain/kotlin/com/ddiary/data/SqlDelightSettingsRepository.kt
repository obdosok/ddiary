package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [SettingsRepository]; the injected I/O dispatcher runs both writes and
 * observations (docs/specs/0003-core-data.md; ADR 0007). `user_settings` is a singleton row
 * (`id = 1`): a missing row reads as the defaults (`MG_DL`, no default site), and each write
 * upserts the row while leaving the other setting column untouched. Stored `display_unit` values
 * are the stable codes mapped in `DisplayUnitStorageCode.kt` rather than enum names; an unknown
 * code reads as `MG_DL`. `default_injection_site` stores an `InjectionSite.value` with no SQL
 * foreign key; `:diary` validates it and hiding a site clears it in the same transaction.
 */
class SqlDelightSettingsRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : SettingsRepository {
    private val queries = database.userSettingsQueries

    override fun observeDisplayUnit(): Flow<DisplayUnit> =
        queries.selectDisplayUnit().asFlow().mapToOneOrNull(ioDispatcher).map { code ->
            displayUnitFromStorageCode(code)
        }

    override suspend fun setDisplayUnit(unit: DisplayUnit): Unit = withContext(ioDispatcher) {
        val code = unit.toStorageCode()
        database.transaction {
            // The SQLDelight sqlite_3_18 dialect does not parse ON CONFLICT DO UPDATE; insert-if-missing
            // plus update in one transaction is the upsert and leaves default_injection_site untouched.
            queries.insertDisplayUnitIfMissing(code = code)
            queries.updateDisplayUnit(code = code)
        }
    }

    override fun observeDefaultInjectionSite(): Flow<InjectionSite?> =
        queries.selectDefaultInjectionSite().asFlow().mapToOneOrNull(ioDispatcher).map { row ->
            row?.default_injection_site?.let(::InjectionSite)
        }

    override suspend fun setDefaultInjectionSite(site: InjectionSite?): Unit =
        withContext(ioDispatcher) {
            val stored = site?.value
            database.transaction {
                // Same insert-if-missing plus update upsert as the display unit; display_unit stays untouched.
                queries.insertDefaultInjectionSiteIfMissing(site = stored)
                queries.updateDefaultInjectionSite(site = stored)
            }
        }
}
