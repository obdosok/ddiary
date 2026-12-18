package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.AiSettings
import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [SettingsRepository] on the injected I/O dispatcher (ADR 0007). A missing
 * row reads as defaults; each setting upserts its own column without touching the other. Stored
 * `display_unit` codes map through `DisplayUnitStorageCode.kt`, and `default_injection_site` stores
 * an `InjectionSite.value` (no SQL foreign key; validated and cleared by `:diary`).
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

    override fun observeAiSettings(): Flow<AiSettings> =
        queries.selectAiSettings().asFlow().mapToOneOrNull(ioDispatcher).map { row ->
            row?.let {
                AiSettings(
                    provider = it.llm_provider,
                    baseUrl = it.llm_base_url,
                    model = it.llm_model,
                    consentHost = it.llm_consent_host,
                    consentAtMs = it.llm_consent_at_ms,
                )
            } ?: AiSettings()
        }

    override suspend fun setAiProvider(provider: String?, baseUrl: String?, model: String?): Unit =
        withContext(ioDispatcher) {
            database.transaction {
                queries.insertRowIfMissing()
                queries.updateAiProvider(provider = provider, base_url = baseUrl, model = model)
            }
        }

    override suspend fun setAiConsent(host: String, atMs: Long): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insertRowIfMissing()
            queries.updateAiConsent(host = host, at_ms = atMs)
        }
    }

    override suspend fun clearAiConsent(): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insertRowIfMissing()
            queries.updateAiConsent(host = null, at_ms = null)
        }
    }
}
