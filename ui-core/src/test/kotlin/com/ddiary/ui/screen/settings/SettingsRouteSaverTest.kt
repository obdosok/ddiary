package com.ddiary.ui.screen.settings

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsRouteSaverTest {
    private val saver = settingsRouteSaver()

    @Test
    fun siteEditRoundTripsWithAndWithoutId() {
        val scope = SaverScope { true }
        assertEquals(
            SettingsRoute.SiteEdit("site-1"),
            with(saver) { scope.save(SettingsRoute.SiteEdit("site-1")) }?.let(saver::restore),
        )
        assertEquals(
            SettingsRoute.SiteEdit(null),
            with(saver) { scope.save(SettingsRoute.SiteEdit(null)) }?.let(saver::restore),
        )
    }

    @Test
    fun aiRouteRoundTrips() {
        val scope = SaverScope { true }
        assertEquals(
            SettingsRoute.AI,
            with(saver) { scope.save(SettingsRoute.AI) }?.let(saver::restore),
        )
    }

    @Test
    fun everySectionRouteRoundTrips() {
        val scope = SaverScope { true }
        listOf(
            SettingsRoute.INSULINS,
            SettingsRoute.RANGE_ALERTS,
            SettingsRoute.DATA_SOURCES,
            SettingsRoute.BACKGROUND,
            SettingsRoute.DISPLAY,
            SettingsRoute.APP,
            SettingsRoute.FOOD_AI,
        ).forEach { route ->
            assertEquals(route, with(saver) { scope.save(route) }?.let(saver::restore))
        }
    }
}
