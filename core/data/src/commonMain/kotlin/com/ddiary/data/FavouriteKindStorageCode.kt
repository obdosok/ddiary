package com.ddiary.data

import com.ddiary.diary.FavouriteKind

/** Maps [FavouriteKind] to its stable `favourite.kind` storage code (docs/specs/0003-core-data.md item 4a). */
internal fun FavouriteKind.toStorageCode(): String = when (this) {
    FavouriteKind.COMPONENT -> "component"
    FavouriteKind.MEAL -> "meal"
}

/** Maps a stored `favourite.kind` code to [FavouriteKind]; with the table CHECK an unknown code is a corrupt file. */
internal fun favouriteKindFromStorageCode(code: String): FavouriteKind = when (code) {
    "component" -> FavouriteKind.COMPONENT
    "meal" -> FavouriteKind.MEAL
    else -> error("Unknown favourite kind code")
}
