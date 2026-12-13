package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Keeps the Android SQLite driver behind `:core:data`'s `androidMain`, so the catalogued KMP storage
 * module is the only place Android imports appear (architecture 6; T03.13).
 */
class AndroidSqliteDriverPlacementTest {
    @Test
    fun androidDriverFactoryExistsOnlyInCoreDataAndroidMain() {
        val users = Konsist.scopeFromProject().files.filter { file ->
            file.imports.any { it.name.startsWith(ANDROID_DRIVER_PREFIX) }
        }

        assertEquals(1, users.size, "Expected exactly one Android driver factory, found: ${users.map { it.path }}")
        assertTrue(
            users.single().path.replace('\\', '/').contains("core/data/src/androidMain/"),
            "The Android driver factory must live in core/data/src/androidMain",
        )
    }

    @Test
    fun coreDataAndroidImportsStayOutOfOtherSourceSets() {
        val offenders = coreDataSources().filter { file ->
            val path = file.path.replace('\\', '/')
            !path.contains("core/data/src/androidMain/") &&
                file.imports.any { import -> ANDROID_RUNTIME_PREFIXES.any { import.name.startsWith(it) } }
        }

        assertEquals(emptyList(), offenders.map { it.path }, "Android imports leaked outside core/data androidMain")
    }

    @Test
    fun androidDriverIsNotReferencedOutsideCoreData() {
        val offenders = Konsist.scopeFromProject().files.filter { file ->
            !file.path.replace('\\', '/').contains("core/data/src/") &&
                file.imports.any { it.name.startsWith(ANDROID_DRIVER_PREFIX) }
        }

        assertEquals(emptyList(), offenders.map { it.path }, "The Android SQLite driver is core/data-only")
    }

    private fun coreDataSources() =
        Konsist.scopeFromProject().files.filter { it.path.replace('\\', '/').contains("core/data/src/") }

    private companion object {
        const val ANDROID_DRIVER_PREFIX = "app.cash.sqldelight.driver.android."
        val ANDROID_RUNTIME_PREFIXES = listOf("android.", "androidx.")
    }
}
