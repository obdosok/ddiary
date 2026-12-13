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
        val users = driverImportFiles(projectSources())

        assertEquals(1, users.size, "Expected exactly one Android driver factory, found: $users")
        assertTrue(
            users.single().replace('\\', '/').contains("core/data/src/androidMain/"),
            "The Android driver factory must live in core/data/src/androidMain, was: ${users.single()}",
        )
    }

    @Test
    fun coreDataAndroidImportsStayOutOfOtherSourceSets() {
        assertEquals(emptyList(), coreDataAndroidImportLeaks(coreDataSources()))
    }

    @Test
    fun bomPrefixedAndroidImportIsStillFlagged() {
        val bom = "\uFEFF"
        val commonMainLeak = KotlinSourceFile(
            "core/data/src/commonMain/kotlin/Foo.kt",
            bom + "package com.ddiary.data\n\nimport android.content.Context\n",
        )
        val factory = KotlinSourceFile(
            "core/data/src/androidMain/kotlin/Foo.kt",
            bom + "package com.ddiary.data\n\nimport app.cash.sqldelight.driver.android.AndroidSqliteDriver\n",
        )

        assertEquals(listOf(commonMainLeak.path), coreDataAndroidImportLeaks(listOf(commonMainLeak)))
        assertEquals(listOf(factory.path), driverImportFiles(listOf(factory)))
    }

    private fun projectSources(): List<KotlinSourceFile> =
        Konsist.scopeFromProject().files.map { file -> KotlinSourceFile(file.path, file.text) }

    private fun coreDataSources(): List<KotlinSourceFile> =
        projectSources().filter { it.path.replace('\\', '/').contains("core/data/src/") }
}

internal data class KotlinSourceFile(val path: String, val text: String)

internal fun driverImportFiles(files: List<KotlinSourceFile>): List<String> =
    files.filter { file ->
        SourceText.imports(file.text).any { import -> import.startsWith(ANDROID_DRIVER_PREFIX) }
    }.map { it.path }

internal fun coreDataAndroidImportLeaks(files: List<KotlinSourceFile>): List<String> =
    files.filter { file ->
        !file.path.replace('\\', '/').contains("core/data/src/androidMain/") &&
            SourceText.imports(file.text).any { import -> ANDROID_RUNTIME_PREFIXES.any { import.startsWith(it) } }
    }.map { it.path }

private const val ANDROID_DRIVER_PREFIX = "app.cash.sqldelight.driver.android."
private val ANDROID_RUNTIME_PREFIXES = listOf("android.", "androidx.")
