package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.declaration.KoInterfaceDeclaration
import com.lemonappdev.konsist.api.declaration.KoObjectDeclaration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * One public top-level type per production file; sealed subtypes may share their parent's file (T02.28).
 * "File named after the type" is enforced by detekt `MatchingDeclarationName`.
 */
class OneTypePerFileArchTest {
    @Test
    fun flagsSecondPublicTypeButAllowsSealedSubtypesAndNonPublicTypes() {
        val files = listOf(
            FileTypes("Two.kt", listOf(TopLevelType("A"), TopLevelType("B"))),
            FileTypes(
                "Sealed.kt",
                listOf(
                    TopLevelType("Result", isSealed = true),
                    TopLevelType("Success", parentNames = listOf("Result")),
                    TopLevelType("Failure", parentNames = listOf("Result")),
                ),
            ),
            FileTypes("Other.kt", listOf(TopLevelType("Base", isSealed = true), TopLevelType("Stranger"))),
            FileTypes("One.kt", listOf(TopLevelType("Only"))),
            FileTypes("Hidden.kt", listOf(TopLevelType("Only"), TopLevelType("Helper", isPublic = false))),
        )

        val violations = findFilesWithSeveralPublicTypes(files)

        assertEquals(listOf("Two.kt", "Other.kt"), violations.map { it.substringBefore(":") })
    }

    @Test
    fun productionFilesHaveAtMostOnePublicTopLevelType() {
        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")
        val files = scope.files.map { file ->
            val declarations = file.classes(includeNested = false) +
                file.interfaces(includeNested = false) +
                file.objects(includeNested = false)
            FileTypes(
                path = file.path.replace('\\', '/'),
                types = declarations.map { decl ->
                    TopLevelType(
                        name = decl.name,
                        isPublic = decl.hasPublicOrDefaultModifier,
                        isSealed = when (decl) {
                            is KoClassDeclaration -> decl.hasSealedModifier
                            is KoInterfaceDeclaration -> decl.hasSealedModifier
                            else -> false
                        },
                        parentNames = decl.parents().map { it.name },
                    )
                },
            )
        }

        val violations = findFilesWithSeveralPublicTypes(files)

        assertEquals(
            emptyList(),
            violations,
            "Split into one public top-level type per file (sealed subtypes may stay with their parent):\n" +
                violations.joinToString("\n"),
        )
    }

    internal data class TopLevelType(
        val name: String,
        val isPublic: Boolean = true,
        val isSealed: Boolean = false,
        val parentNames: List<String> = emptyList(),
    )

    internal data class FileTypes(val path: String, val types: List<TopLevelType>)

    private companion object {
        fun findFilesWithSeveralPublicTypes(files: List<FileTypes>): List<String> =
            files.mapNotNull { file ->
                val sealedNames = file.types.filter { it.isSealed }.map { it.name }.toSet()
                val publicTypes = file.types
                    .filter { it.isPublic }
                    .filterNot { type -> type.parentNames.any { it in sealedNames } }
                if (publicTypes.size > 1) {
                    "${file.path}: ${publicTypes.joinToString { it.name }}"
                } else {
                    null
                }
            }
    }
}
