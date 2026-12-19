package com.ddiary.dataf

/**
 * Typed storage failure of the Level F database (docs/specs/0009-data-f.md). The message never
 * carries a serial or a value; [cause] keeps the original SQLite error for the caller's logger.
 */
class LevelFStorageException(
    val reason: Reason,
    cause: Throwable? = null,
) : Exception("Level F storage failure: ${reason.name}", cause) {
    enum class Reason { DATABASE_FAILURE, UNKNOWN_SESSION, UNKNOWN_CHECK }
}
