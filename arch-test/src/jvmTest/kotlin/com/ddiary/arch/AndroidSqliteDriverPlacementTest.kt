package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Keeps the Android SQLite driver behind the two storage modules' `androidMain` (`:core:data` and
 * `:data-f`), so the catalogued KMP storage modules are the only places Android imports appear
 * (architecture 6; T03.13, T08.2).
 */
class AndroidSqliteDriverPlacementTest {
    @Test
    fun androidDriverFactoriesExistOnlyInStorageModulesAndroidMain() {
        val users = driverImportFiles(projectSources()).map { it.replace('\\', '/') }

        assertEquals(emptyList(), driverImportFilesOutsideAndroidMain(projectSources()))
        assertEquals(
            1,
            users.count { it.contains(DATA_ANDROID_MAIN) },
            "Expected one factory in $DATA_ANDROID_MAIN: $users",
        )
        assertEquals(
            1,
            users.count { it.contains(DATA_F_ANDROID_MAIN) },
            "Expected one factory in $DATA_F_ANDROID_MAIN: $users",
        )
        assertEquals(2, users.size, "Expected exactly two Android driver factories, found: $users")
    }

    @Test
    fun storageModulesAndroidImportsStayOutOfOtherSourceSets() {
        assertEquals(emptyList(), storageModuleAndroidImportLeaks(storageModuleSources()))
    }

    @Test
    fun driverImportInDataFCommonMainIsFlagged() {
        val leak = KotlinSourceFile(
            "data-f/src/commonMain/kotlin/Foo.kt",
            "import app.cash.sqldelight.driver.android.AndroidSqliteDriver\nimport android.content.Context\n",
        )

        assertEquals(listOf(leak.path), driverImportFilesOutsideAndroidMain(listOf(leak)))
        assertEquals(listOf(leak.path), storageModuleAndroidImportLeaks(listOf(leak)))
    }

    @Test
    fun bomPrefixedAndroidImportIsStillFlagged() {
        val bom = "﻿"
        val commonMainLeak = KotlinSourceFile(
            "core/data/src/commonMain/kotlin/Foo.kt",
            bom + "import android.content.Context\n",
        )
        val factory = KotlinSourceFile(
            "core/data/src/androidMain/kotlin/Foo.kt",
            bom + "import app.cash.sqldelight.driver.android.AndroidSqliteDriver\n",
        )

        assertEquals(listOf(commonMainLeak.path), storageModuleAndroidImportLeaks(listOf(commonMainLeak)))
        assertEquals(listOf(factory.path), driverImportFiles(listOf(factory)))
    }

    private fun projectSources(): List<KotlinSourceFile> =
        Konsist.scopeFromProject().files.map { file -> KotlinSourceFile(file.path, file.text) }

    private fun storageModuleSources(): List<KotlinSourceFile> =
        projectSources().filter { source ->
            val path = source.path.replace('\\', '/')
            STORAGE_MODULE_SOURCES.any { path.contains(it) }
        }

    private companion object {
        const val DATA_ANDROID_MAIN = "core/data/src/androidMain/"
        const val DATA_F_ANDROID_MAIN = "data-f/src/androidMain/"
    }
}

internal data class KotlinSourceFile(val path: String, val text: String)

internal fun driverImportFiles(files: List<KotlinSourceFile>): List<String> =
    files.filter { file ->
        SourceText.imports(file.text).any { import -> import.startsWith(ANDROID_DRIVER_PREFIX) }
    }.map { it.path }

internal fun driverImportFilesOutsideAndroidMain(files: List<KotlinSourceFile>): List<String> =
    driverImportFiles(files).filter { path -> ANDROID_MAIN_ROOTS.none { path.replace('\\', '/').contains(it) } }

internal fun storageModuleAndroidImportLeaks(files: List<KotlinSourceFile>): List<String> =
    files.filter { file ->
        ANDROID_MAIN_ROOTS.none { file.path.replace('\\', '/').contains(it) } &&
            SourceText.imports(file.text).any { import -> ANDROID_RUNTIME_PREFIXES.any { import.startsWith(it) } }
    }.map { it.path }

private const val ANDROID_DRIVER_PREFIX = "app.cash.sqldelight.driver.android."
private val ANDROID_RUNTIME_PREFIXES = listOf("android.", "androidx.")
private val ANDROID_MAIN_ROOTS = listOf("core/data/src/androidMain/", "data-f/src/androidMain/")
private val STORAGE_MODULE_SOURCES = listOf("core/data/src/", "data-f/src/")
