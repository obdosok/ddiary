package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.Injection_site
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.CustomInjectionSite
import com.ddiary.diary.InjectionSiteRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [InjectionSiteRepository]; the injected I/O dispatcher runs observations
 * and writes (docs/specs/0003-core-data.md; ADR 0007). Observations keep hidden sites in
 * `site_order`, inserts append after the current maximum, and hiding clears
 * `user_settings.default_injection_site` when it matches the hidden site id in the same
 * transaction (D130; UI spec 0005).
 */
class SqlDelightInjectionSiteRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : InjectionSiteRepository {
    private val queries = database.injectionSiteQueries
    private val settingsQueries = database.userSettingsQueries

    override fun observeSites(): Flow<List<CustomInjectionSite>> =
        queries.selectAll().asFlow().mapToList(ioDispatcher).map { rows -> rows.map(::toSite) }

    override suspend fun insertCustom(site: CustomInjectionSite): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insertCustom(id = site.id, name = site.name)
        }
    }

    override suspend fun renameCustom(id: String, name: String): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.renameCustom(id = id, name = name)
        }
    }

    override suspend fun setHidden(id: String, hidden: Boolean): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.setHidden(id = id, is_hidden = if (hidden) 1L else 0L)
            if (hidden) settingsQueries.clearDefaultInjectionSiteIfMatches(site_id = id)
        }
    }

    private fun toSite(row: Injection_site): CustomInjectionSite = CustomInjectionSite(
        id = row.id,
        name = row.name,
        isHidden = row.is_hidden != 0L,
    )
}
