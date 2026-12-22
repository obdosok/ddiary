package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.Favourite as FavouriteRow
import com.ddiary.data.db.Favourite_component
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.diary.FavouriteRepository
import com.ddiary.domain.meal.MealComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [FavouriteRepository]; the injected I/O dispatcher runs writes and reads
 * (docs/specs/0003-core-data.md item 4a; ADR 0007). Names are normalized in Kotlin so Cyrillic and
 * other Unicode names match, and pinning the same kind and name replaces the payload atomically.
 */
class SqlDelightFavouriteRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : FavouriteRepository {
    private val queries = database.favouriteQueries

    override fun observeFavourites(): Flow<List<Favourite>> =
        queries.selectAll()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> withContext(ioDispatcher) { toFavourites(rows) } }

    override suspend fun save(id: String, favourite: Favourite): Unit = withContext(ioDispatcher) {
        database.transaction {
            val kind = favourite.kind.toStorageCode()
            val nameKey = Favourite.nameKey(favourite.name)
            val existing = queries.selectByKindAndNameKey(kind = kind, name_key = nameKey).executeAsOneOrNull()
            val favouriteId = if (existing == null) {
                queries.insert(
                    id = id,
                    kind = kind,
                    name = favourite.name,
                    name_key = nameKey,
                    portion_factor = favourite.portionFactor,
                    pinned_at_ms = favourite.pinnedAtMs,
                )
                id
            } else {
                queries.update(
                    name = favourite.name,
                    portion_factor = favourite.portionFactor,
                    pinned_at_ms = favourite.pinnedAtMs,
                    id = existing.id,
                )
                existing.id
            }
            queries.deleteComponents(favouriteId)
            insertComponents(favouriteId, favourite.components)
        }
    }

    override suspend fun unpin(kind: FavouriteKind, name: String): Unit = withContext(ioDispatcher) {
        database.transaction {
            val existing = queries.selectByKindAndNameKey(
                kind = kind.toStorageCode(),
                name_key = Favourite.nameKey(name),
            ).executeAsOneOrNull() ?: return@transaction
            queries.deleteComponents(existing.id)
            queries.deleteById(existing.id)
        }
    }

    private fun insertComponents(favouriteId: String, components: List<MealComponent>) {
        components.forEachIndexed { index, component ->
            val columns = component.toColumns()
            queries.insertComponent(
                favourite_id = favouriteId,
                component_order = index.toLong(),
                name = columns.name,
                unit_code = columns.unitCode,
                quantity = columns.quantity,
                grams_per_unit = columns.gramsPerUnit,
                texture = columns.texture,
                is_dish = if (columns.isDish) 1L else 0L,
                macro_source = columns.macroSource,
                carbs_g = columns.carbsG,
                protein_g = columns.proteinG,
                fat_g = columns.fatG,
                sugars_share = columns.sugarsShare,
            )
        }
    }

    private fun toFavourites(rows: List<FavouriteRow>): List<Favourite> {
        if (rows.isEmpty()) return emptyList()
        val componentsByFavouriteId = queries.selectComponentsByFavouriteIds(rows.map { it.id })
            .executeAsList()
            .groupBy { it.favourite_id }
        return rows.map { row ->
            Favourite(
                kind = favouriteKindFromStorageCode(row.kind),
                name = row.name,
                components = componentsByFavouriteId[row.id].orEmpty().map(::toComponent),
                portionFactor = row.portion_factor,
                pinnedAtMs = row.pinned_at_ms,
            )
        }
    }

    private fun toComponent(row: Favourite_component): MealComponent = MealComponentColumns(
        name = row.name,
        unitCode = row.unit_code,
        quantity = row.quantity,
        gramsPerUnit = row.grams_per_unit,
        texture = row.texture,
        isDish = row.is_dish != 0L,
        macroSource = row.macro_source,
        carbsG = row.carbs_g,
        proteinG = row.protein_g,
        fatG = row.fat_g,
        sugarsShare = row.sugars_share,
    ).toComponent()
}
