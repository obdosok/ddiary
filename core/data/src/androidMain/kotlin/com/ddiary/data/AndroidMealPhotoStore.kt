package com.ddiary.data

import android.content.Context
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.MealPhotoStore
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File

/**
 * Builds the meal photo store over `filesDir/meal-photos/`: app-private, never shared storage and never
 * the cache directory (architecture 4.6; docs/specs/0003-core-data.md). Pass the application context.
 */
fun createAndroidMealPhotoStore(
    context: Context,
    idGenerator: IdGenerator,
    clock: Clock,
    logger: Logger,
    ioDispatcher: CoroutineDispatcher,
): MealPhotoStore = FileMealPhotoStore(
    files = DirectoryPhotoFiles(File(context.filesDir, MEAL_PHOTO_DIRECTORY)),
    idGenerator = idGenerator,
    clock = clock,
    logger = logger,
    ioDispatcher = ioDispatcher,
)

internal const val MEAL_PHOTO_DIRECTORY = "meal-photos"
