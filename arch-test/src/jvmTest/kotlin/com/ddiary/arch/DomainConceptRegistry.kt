package com.ddiary.arch

/** A single type-name pattern from the Domain Concepts registry table. */
internal data class TypeNamePattern(
    val glob: String,
    val enumOnly: Boolean = false,
    val requiresTypeRef: String? = null,
) {
    private val nameRegex: Regex = globToRegex(glob)

    fun matches(typeName: String, isEnum: Boolean, declarationText: String): Boolean {
        val nameOk = nameRegex.matches(typeName)
        val enumOk = !enumOnly || isEnum
        val refOk = requiresTypeRef == null || Regex("""\b${Regex.escape(requiresTypeRef)}\b""")
            .containsMatchIn(declarationText)
        return nameOk && enumOk && refOk
    }

    private companion object {
        fun globToRegex(glob: String): Regex {
            val escaped = glob.split("*").joinToString(".*") { Regex.escape(it) }
            return Regex("^$escaped$")
        }
    }
}

/** One row from the `## Domain Concepts` table in `docs/specs/0001-core-domain.md`. */
internal data class DomainConceptEntry(
    val concept: String,
    val owningModule: String,
    val owningTask: String,
    val patterns: List<TypeNamePattern>,
)

/** A public production type inspected against the domain concept registry. */
internal data class PublicTypeCandidate(
    val relativeFilePath: String,
    val moduleName: String,
    val typeName: String,
    val isEnum: Boolean,
    val declarationText: String,
)

/** Identifies one temporarily allowlisted violating type in a specific file. */
internal data class AllowlistKey(
    val relativeFilePath: String,
    val typeName: String,
) {
    override fun toString(): String = "$relativeFilePath#$typeName"
}

/** Result of evaluating public types against the registry and temporary allowlist. */
internal data class RegistryCheckReport(
    val violations: List<String>,
    val staleAllowlistEntries: List<AllowlistKey>,
)

internal object DomainConceptRegistry {
    private const val EXPECTED_COLUMNS = 4
    private val SECTION_HEADING = Regex("""^##\s+Domain\s+Concepts\s*$""", RegexOption.IGNORE_CASE)
    private val ANY_H2_HEADING = Regex("""^##\s+""")
    private val SEPARATOR_CELL = Regex("""^:?-{3,}:?$""")
    private val TASK_ID_PATTERN = Regex("""\bT\d+\.\d+\b""")
    private val PATTERN_ITEM = Regex(
        """`([^`]+)`(?:\s*\(\s*(enum|holds\s+`([^`]+)`)\s*\))?""",
    )

    fun parseTable(markdown: String): List<DomainConceptEntry> {
        val sectionLines = extractSectionLines(markdown)
        val tableLines = sectionLines.filter { it.trim().startsWith("|") }
        if (tableLines.size < 3) {
            return emptyList()
        }
        return tableLines.drop(1).mapNotNull { line -> parseRow(line) }
    }

    fun moduleFromRelativePath(relativeFilePath: String): String {
        val normalized = relativeFilePath.replace('\\', '/').trimStart('/')
        val modulePrefix = normalized.substringBefore("/src/", missingDelimiterValue = "")
        return if (modulePrefix.isEmpty()) "" else ":" + modulePrefix.replace('/', ':')
    }

    fun evaluate(
        entries: List<DomainConceptEntry>,
        candidates: List<PublicTypeCandidate>,
        allowlist: Map<AllowlistKey, String>,
    ): RegistryCheckReport {
        val violations = mutableListOf<String>()
        val matchedAllowlistKeys = mutableSetOf<AllowlistKey>()

        for (candidate in candidates) {
            val matchedEntries = entries.filter { entry ->
                entry.owningModule != candidate.moduleName &&
                    entry.patterns.any { pattern ->
                        pattern.matches(candidate.typeName, candidate.isEnum, candidate.declarationText)
                    }
            }
            for (entry in matchedEntries) {
                val allowKey = findAllowlistKey(candidate.relativeFilePath, candidate.typeName, allowlist)
                if (allowKey != null) {
                    matchedAllowlistKeys.add(allowKey)
                } else {
                    violations.add(
                        "${candidate.relativeFilePath}: public type '${candidate.typeName}' in " +
                            "'${candidate.moduleName}' matches concept '${entry.concept}' owned by " +
                            "'${entry.owningModule}' (${entry.owningTask})",
                    )
                }
            }
        }

        val stale = allowlist.keys.filter { key -> key !in matchedAllowlistKeys }
        return RegistryCheckReport(violations = violations, staleAllowlistEntries = stale)
    }

    private fun extractSectionLines(markdown: String): List<String> {
        val lines = markdown.lines()
        val startIdx = lines.indexOfFirst { SECTION_HEADING.matches(it.trim()) }
        if (startIdx == -1) {
            return emptyList()
        }
        val result = mutableListOf<String>()
        for (i in (startIdx + 1) until lines.size) {
            if (ANY_H2_HEADING.containsMatchIn(lines[i].trim())) {
                break
            }
            result.add(lines[i])
        }
        return result
    }

    private fun parseRow(line: String): DomainConceptEntry? {
        val cells = line.trim().trim('|').split('|').map { it.trim() }
        if (cells.size < EXPECTED_COLUMNS || cells.all { SEPARATOR_CELL.matches(it) }) {
            return null
        }
        val concept = cells[0].trim('`', ' ')
        val owningModule = cells[1].trim('`', ' ')
        val owningTask = TASK_ID_PATTERN.find(cells[2])?.value ?: cells[2].trim('`', ' ')
        val patterns = parsePatterns(cells[3])
        return if (concept.isNotEmpty() && owningModule.isNotEmpty() && patterns.isNotEmpty()) {
            DomainConceptEntry(concept, owningModule, owningTask, patterns)
        } else {
            null
        }
    }

    private fun parsePatterns(cell: String): List<TypeNamePattern> =
        PATTERN_ITEM.findAll(cell).map { match ->
            val glob = match.groupValues[1].trim()
            val qualifier = match.groupValues[2].trim()
            val heldType = match.groupValues[3].trim().ifEmpty { null }
            TypeNamePattern(
                glob = glob,
                enumOnly = qualifier == "enum",
                requiresTypeRef = heldType,
            )
        }.toList()

    private fun findAllowlistKey(
        relativeFilePath: String,
        typeName: String,
        allowlist: Map<AllowlistKey, String>,
    ): AllowlistKey? {
        val normalized = relativeFilePath.replace('\\', '/')
        return allowlist.keys.firstOrNull { key ->
            key.typeName == typeName &&
                (normalized == key.relativeFilePath || normalized.endsWith("/${key.relativeFilePath}"))
        }
    }
}
