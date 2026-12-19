package com.ddiary.ui.barcode

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedPreferencesBarcodeNoteStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theNoteIsNewUntilMarkedAndStaysMarkedForANewStore() = runTest {
        assertFalse(SharedPreferencesBarcodeNoteStore(context).wasShown())

        SharedPreferencesBarcodeNoteStore(context).markShown()

        assertTrue(SharedPreferencesBarcodeNoteStore(context).wasShown())
    }
}
