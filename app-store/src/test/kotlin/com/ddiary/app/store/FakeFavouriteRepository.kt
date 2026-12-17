package com.ddiary.app.store

import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.diary.FavouriteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Empty in-memory favourites for composer wiring tests; favourites are not exercised here. */
internal class FakeFavouriteRepository : FavouriteRepository {
    private val favourites = MutableStateFlow<List<Favourite>>(emptyList())

    override fun observeFavourites(): Flow<List<Favourite>> = favourites

    override suspend fun save(id: String, favourite: Favourite) = Unit

    override suspend fun unpin(kind: FavouriteKind, name: String) = Unit
}
