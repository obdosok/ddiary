package com.ddiary.app.full

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** The tablet weight of the dextrose row in the Level B preferences file; no default (UI spec 0014, T10.85). */
internal class SharedPreferencesDextroseWeight(private val preferences: SharedPreferences) {
    fun observe(): Flow<Double?> = callbackFlow {
        trySend(stored())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == KEY) trySend(stored())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    // A stored value outside the allowed range reads as not set, so the dialog asks again.
    private fun stored(): Double? {
        if (!preferences.contains(KEY)) return null
        val grams = java.lang.Double.longBitsToDouble(preferences.getLong(KEY, 0L))
        return grams.takeIf { it.isFinite() && it in MIN_GRAMS..MAX_GRAMS }
    }

    suspend fun save(grams: Double) {
        require(grams.isFinite() && grams in MIN_GRAMS..MAX_GRAMS) { "Tablet weight out of range" }
        withContext(Dispatchers.IO) {
            val editor = preferences.edit()
            editor.putLong(KEY, java.lang.Double.doubleToRawLongBits(grams))
            check(editor.commit()) { "Level B settings commit failed" }
        }
    }

    private companion object {
        const val KEY = "dextrose_tablet_grams"
        const val MIN_GRAMS = 0.5
        const val MAX_GRAMS = 20.0
    }
}
