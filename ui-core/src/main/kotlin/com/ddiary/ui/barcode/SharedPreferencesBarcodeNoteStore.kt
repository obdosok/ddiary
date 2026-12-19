package com.ddiary.ui.barcode

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps the one-time note flag in a private preferences file; it holds no health data. */
class SharedPreferencesBarcodeNoteStore(context: Context) : BarcodeNoteStore {
    private val preferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override suspend fun wasShown(): Boolean = withContext(Dispatchers.IO) { preferences.getBoolean(KEY, false) }

    override suspend fun markShown() = withContext(Dispatchers.IO) { preferences.edit().putBoolean(KEY, true).apply() }

    private companion object {
        const val FILE = "ddiary_hints"
        const val KEY = "barcode_note_shown"
    }
}
