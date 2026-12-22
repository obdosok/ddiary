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

    /** Sections of the start screen (UI spec 0005, "Settings start screen"). */
    data object INSULINS : Screen
    data object RANGE_ALERTS : Screen
    data object DATA_SOURCES : Screen
    data object BACKGROUND : Screen
    data object DISPLAY : Screen
    data object APP : Screen

    /** The "Food and AI" section; only an app that supplies [SettingsAppInfo.foodAiRows] has it. */
    data object FOOD_AI : Screen

    data object BASAL_SCHEDULE : SettingsRoute

    data object AI : SettingsRoute

    data object ERROR_LOG : SettingsRoute

    data class InsulinEdit(val insulinId: String?) : SettingsRoute

    data class SiteEdit(val siteId: String?) : SettingsRoute
}

private val sectionRoutes: Map<String, SettingsRoute> = mapOf(
    "LIST" to SettingsRoute.LIST,
    "INSULINS" to SettingsRoute.INSULINS,
    "RANGE_ALERTS" to SettingsRoute.RANGE_ALERTS,
    "DATA_SOURCES" to SettingsRoute.DATA_SOURCES,
    "BACKGROUND" to SettingsRoute.BACKGROUND,
    "DISPLAY" to SettingsRoute.DISPLAY,
    "APP" to SettingsRoute.APP,
    "FOOD_AI" to SettingsRoute.FOOD_AI,
)

private val screenRoutes: Map<String, SettingsRoute> = mapOf(
    "CATALOG" to SettingsRoute.CATALOG,
    "SITES" to SettingsRoute.SITES,
    "ABOUT" to SettingsRoute.ABOUT,
    "BASAL_SCHEDULE" to SettingsRoute.BASAL_SCHEDULE,
    "AI" to SettingsRoute.AI,
    "ERROR_LOG" to SettingsRoute.ERROR_LOG,
)

private val simpleRoutes: Map<String, SettingsRoute> = sectionRoutes + screenRoutes

private fun saveSettingsRoute(route: SettingsRoute): List<String> = when (route) {
    is SettingsRoute.InsulinEdit -> listOf("INSULIN_EDIT", route.insulinId.orEmpty())
    is SettingsRoute.SiteEdit -> listOf("SITE_EDIT", route.siteId.orEmpty())
    else -> listOf(simpleRoutes.entries.first { it.value == route }.key)
}

/** Saves the hoisted route across rotation; a blank id means the add form. */
fun settingsRouteSaver(): Saver<SettingsRoute, Any> = listSaver(
    save = { route -> saveSettingsRoute(route) },
    restore = { saved ->
        when (val key = saved.firstOrNull()) {
            "INSULIN_EDIT" -> SettingsRoute.InsulinEdit(saved.getOrNull(1)?.takeIf { it.isNotEmpty() })
            "SITE_EDIT" -> SettingsRoute.SiteEdit(saved.getOrNull(1)?.takeIf { it.isNotEmpty() })
            else -> simpleRoutes[key] ?: SettingsRoute.LIST
        }
    },
)
