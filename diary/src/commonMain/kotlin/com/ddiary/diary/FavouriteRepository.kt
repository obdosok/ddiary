package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for favourites, implemented by `:core:data` (ADR 0007; docs/specs/0003-core-data.md
 * item 4a). [observeFavourites] returns newest pin first. [save] uses [id] for a new row and replaces
 * the payload and components of an existing favourite with the same kind and normalized name in one
 * transaction; [unpin] deletes the favourite and its components.
 */
interface FavouriteRepository {
    fun observeFavourites(): Flow<List<Favourite>>

    suspend fun save(id: String, favourite: Favourite)

    suspend fun unpin(kind: FavouriteKind, name: String)
}
