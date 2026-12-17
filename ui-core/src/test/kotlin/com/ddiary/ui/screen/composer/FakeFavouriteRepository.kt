package com.ddiary.ui.screen.composer

import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.diary.FavouriteRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

internal class FakeFavouriteRepository : FavouriteRepository {
    val saved = mutableListOf<Favourite>()
    val unpinned = mutableListOf<Pair<FavouriteKind, String>>()
    var observeFailure: Throwable? = null
    var saveFailure: Throwable? = null
    var unpinFailure: Throwable? = null
    var saveGate: CompletableDeferred<Unit>? = null
    private val favourites = MutableStateFlow<List<Favourite>>(emptyList())

    fun seed(vararg items: Favourite) {
        favourites.value = items.toList()
    }

    override fun observeFavourites(): Flow<List<Favourite>> {
        observeFailure?.let { failure -> return flow { throw failure } }
        return favourites
    }

    override suspend fun save(id: String, favourite: Favourite) {
        saveGate?.await()
        saveFailure?.let { throw it }
        saved += favourite
        favourites.value = (favourites.value.filterNot { it.sameAs(favourite.kind, favourite.name) } + favourite)
            .sortedByDescending { it.pinnedAtMs }
    }

    override suspend fun unpin(kind: FavouriteKind, name: String) {
        unpinFailure?.let { throw it }
        unpinned += kind to name
        favourites.value = favourites.value.filterNot { it.sameAs(kind, name) }
    }

    private fun Favourite.sameAs(otherKind: FavouriteKind, otherName: String): Boolean =
        kind == otherKind && Favourite.nameKey(name) == Favourite.nameKey(otherName)
}
