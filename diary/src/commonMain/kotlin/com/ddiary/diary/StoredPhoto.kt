package com.ddiary.diary

/** One stored photo file with its last-write time, which the sweep uses to spare fresh files. */
data class StoredPhoto(val ref: PhotoRef, val modifiedAtMs: Long)
