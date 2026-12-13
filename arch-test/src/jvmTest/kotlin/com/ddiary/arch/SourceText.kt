package com.ddiary.arch

/**
 * Reads Kotlin source text independently of a leading UTF-8 BOM: Konsist yields no imports and no
 * package for BOM-prefixed files, which would silently exempt them from the boundary rules
 * (docs/architecture.md Section 6; T03.13).
 */
internal object SourceText {
    private const val BOM = '\uFEFF'
    private val IMPORT_LINE = Regex("""^import\s+([A-Za-z_][\w.*]*)""")
    private val PACKAGE_LINE = Regex("""^package\s+([A-Za-z_][\w.]*)""")

    fun normalized(text: String): String = text.trimStart(BOM)

    fun imports(text: String): List<String> =
        normalized(text)
            .lineSequence()
            .map { it.trim() }
            .mapNotNull { IMPORT_LINE.find(it)?.groupValues?.get(1) }
            .toList()

    fun packageName(text: String): String? =
        normalized(text)
            .lineSequence()
            .map { it.trim() }
            .firstNotNullOfOrNull { PACKAGE_LINE.find(it)?.groupValues?.get(1) }
}
