package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for custom injection sites, implemented by `:core:data` (ADR 0007;
 * docs/specs/0004-diary.md). [observeSites] keeps hidden sites in stored order so labels still
 * resolve; built-ins are code constants, not rows. [setHidden] never deletes a site and clears the
 * NFC default site when it equals that site's id in the same transaction (D130; UI spec 0005).
 */
interface InjectionSiteRepository {
    fun observeSites(): Flow<List<CustomInjectionSite>>

    suspend fun insertCustom(site: CustomInjectionSite)

    suspend fun renameCustom(id: String, name: String)

    suspend fun setHidden(id: String, hidden: Boolean)
}
