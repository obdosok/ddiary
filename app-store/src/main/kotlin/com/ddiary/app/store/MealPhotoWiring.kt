package com.ddiary.app.store

import android.content.Context
import com.ddiary.common.TraceId
import com.ddiary.data.MealPhotoSweep
import com.ddiary.data.createAndroidMealPhotoStore
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealPhotoStore
import com.ddiary.platform.logging.LoggingComponents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Creates the private meal photo store and sweeps unreferenced photo files once on start, off the main
 * thread (T03.18; docs/specs/0003-core-data.md).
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
    return store
}
