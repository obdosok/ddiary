package com.ddiary.ui.screen.settings

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/** Hoisted Settings sub-route owned by each app shell (UI spec 0013 section 5; UI spec 0005). */
sealed interface SettingsRoute {
    /** Routes rendered by the Settings screen itself. */
    sealed interface Screen : SettingsRoute

    data object LIST : Screen
    data object CATALOG : Screen
    data object SITES : Screen
    data object ABOUT : Screen

    data object BASAL_SCHEDULE : SettingsRoute

    data object AI : SettingsRoute

    data object ERROR_LOG : SettingsRoute

    data class InsulinEdit(val insulinId: String?) : SettingsRoute

    data class SiteEdit(val siteId: String?) : SettingsRoute
}

private fun saveSettingsRoute(route: SettingsRoute): List<String> = when (route) {
    SettingsRoute.LIST -> listOf("LIST")
    SettingsRoute.CATALOG -> listOf("CATALOG")
    SettingsRoute.SITES -> listOf("SITES")
    SettingsRoute.ABOUT -> listOf("ABOUT")
    SettingsRoute.BASAL_SCHEDULE -> listOf("BASAL_SCHEDULE")
    SettingsRoute.AI -> listOf("AI")
    SettingsRoute.ERROR_LOG -> listOf("ERROR_LOG")
    is SettingsRoute.InsulinEdit -> listOf("INSULIN_EDIT", route.insulinId.orEmpty())
    is SettingsRoute.SiteEdit -> listOf("SITE_EDIT", route.siteId.orEmpty())
}

/** Saves the hoisted route across rotation; a blank id means the add form. */
fun settingsRouteSaver(): Saver<SettingsRoute, Any> = listSaver(
    save = { route -> saveSettingsRoute(route) },
    restore = { saved ->
        when (saved.firstOrNull()) {
            "CATALOG" -> SettingsRoute.CATALOG
            "SITES" -> SettingsRoute.SITES
            "ABOUT" -> SettingsRoute.ABOUT
            "BASAL_SCHEDULE" -> SettingsRoute.BASAL_SCHEDULE
            "AI" -> SettingsRoute.AI
            "ERROR_LOG" -> SettingsRoute.ERROR_LOG
            "INSULIN_EDIT" -> SettingsRoute.InsulinEdit(saved.getOrNull(1)?.takeIf { it.isNotEmpty() })
            "SITE_EDIT" -> SettingsRoute.SiteEdit(saved.getOrNull(1)?.takeIf { it.isNotEmpty() })
            else -> SettingsRoute.LIST
        }
    },
)
