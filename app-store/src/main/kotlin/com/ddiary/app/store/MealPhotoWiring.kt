package com.ddiary.app.store

import android.content.Context
import com.ddiary.common.TraceId
import com.ddiary.data.MealPhotoSweep
import com.ddiary.data.createAndroidMealPhotoStore
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealPhotoStore
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.photo.AndroidMealPhotoCapture
import com.ddiary.ui.photo.ContentResolverPhotoSourceReader
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.photo.StoreMealPhotoThumbnails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Creates the private meal photo store and sweeps unreferenced photo files once on start, off the main
 * thread, and clears the last Error log export from the cache (T03.18; T11.26).
 */
internal fun startMealPhotoStore(
    context: Context,
    database: LevelADatabase,
    logging: LoggingComponents,
    scope: CoroutineScope,
): MealPhotoStore {
    val store = createAndroidMealPhotoStore(
        context = context,
        idGenerator = logging.idGenerator,
        clock = logging.clock,
        logger = logging.logger,
        ioDispatcher = Dispatchers.IO,
    )
    val sweep = MealPhotoSweep(database, store, logging.clock, logging.logger, Dispatchers.IO)
    scope.launch(Dispatchers.IO) { sweep.run(TraceId(logging.idGenerator.nextId())) }
    clearLogExport(context, scope)
    return store
}

/** The form's photo collaborators over the private store: the capture step and the thumbnail decoder (T04.33). */
internal fun mealPhotoSupport(context: Context, store: MealPhotoStore, logging: LoggingComponents): MealPhotoSupport =
    MealPhotoSupport(
        store = store,
        capture = AndroidMealPhotoCapture(
            reader = ContentResolverPhotoSourceReader(context.contentResolver),
            logger = logging.logger,
            idGenerator = logging.idGenerator,
            clock = logging.clock,
            dispatcher = Dispatchers.IO,
        ),
        thumbnails = StoreMealPhotoThumbnails(store, logging.idGenerator, Dispatchers.Default),
    )
