package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for custom injection sites, implemented by `:core:data` (ADR 0007). Hidden
 * sites stay in [observeSites]; built-ins are code constants; [setHidden] never deletes and clears
 * a matching default site in the same transaction (D130).
 */
interface InjectionSiteRepository {
    fun observeSites(): Flow<List<CustomInjectionSite>>

    suspend fun insertCustom(site: CustomInjectionSite)

    suspend fun renameCustom(id: String, name: String)

    suspend fun setHidden(id: String, hidden: Boolean)
}
