package com.ddiary.diary

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class FakeFavouriteRepository : FavouriteRepository {
    val savedIds = mutableListOf<String>()
    val saved = mutableListOf<Favourite>()
    val unpinned = mutableListOf<Pair<FavouriteKind, String>>()
    var failure: Throwable? = null
    private val rows = MutableStateFlow<List<Stored>>(emptyList())

    override fun observeFavourites(): Flow<List<Favourite>> = rows.map { stored ->
        stored.map { it.favourite }.sortedByDescending { it.pinnedAtMs }
    }

    override suspend fun save(id: String, favourite: Favourite) {
        failure?.let { throw it }
        savedIds += id
        saved += favourite
        val key = Favourite.nameKey(favourite.name)
        val existing = rows.value.indexOfFirst {
            it.favourite.kind == favourite.kind && Favourite.nameKey(it.favourite.name) == key
        }
        rows.value = if (existing == -1) {
            rows.value + Stored(id, favourite)
        } else {
            rows.value.mapIndexed { index, stored ->
                if (index == existing) stored.copy(favourite = favourite) else stored
            }
        }
    }

    override suspend fun unpin(kind: FavouriteKind, name: String) {
        failure?.let { throw it }
        unpinned += kind to name
        val key = Favourite.nameKey(name)
        rows.value = rows.value.filterNot {
            it.favourite.kind == kind && Favourite.nameKey(it.favourite.name) == key
        }
    }

    fun storedIds(): List<String> = rows.value.map { it.id }

    private data class Stored(val id: String, val favourite: Favourite)
}
