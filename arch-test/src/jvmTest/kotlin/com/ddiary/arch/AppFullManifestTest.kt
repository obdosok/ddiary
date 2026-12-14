package com.ddiary.arch

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Enforces the manifest rules of `app-full/AGENTS.md` and ADR 0002 (T11.27). */
class AppFullManifestTest {
    @Test
    fun shippedManifestPassesAllRules() {
        val manifest = manifestFile()
        val violations = EditionManifestCheck.violations(manifest.readText())
        assertEquals(emptyList(), violations, "Manifest ${manifest.path} violated app-full rules:\n$violations")
    }

    private fun manifestFile(): File {
        val candidates = listOf(
            File("../app-full/src/main/AndroidManifest.xml"),
            File("app-full/src/main/AndroidManifest.xml"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate the :app-full AndroidManifest.xml from ${File(".").absolutePath}")
    }
}
