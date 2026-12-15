package com.ddiary.ui.screen.settings

import com.ddiary.ui.R
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsStringsTest {
    @Test
    fun sitesSummarySeparatorResourceKeepsTheTrailingSpace() {
        assertEquals(
            ", ",
            RuntimeEnvironment.getApplication().getString(R.string.settings_sites_summary_separator),
        )
    }
}
