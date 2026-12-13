package com.ddiary.arch

internal enum class CatalogProperty { TARGET, ROLE, SOURCE_SET }

internal sealed interface ModuleSelector {
    fun isAllowed(entry: ModuleCatalogEntry, sourceSet: String): Boolean

    data class ExplicitModules(val modules: Set<String>) : ModuleSelector {
        override fun isAllowed(entry: ModuleCatalogEntry, sourceSet: String): Boolean = entry.module in modules
    }

    data class CatalogPredicate(
        val property: CatalogProperty,
        val negated: Boolean,
        val expectedValue: String,
    ) : ModuleSelector {
        override fun isAllowed(entry: ModuleCatalogEntry, sourceSet: String): Boolean {
            val actual = when (property) {
                CatalogProperty.TARGET -> entry.target
                CatalogProperty.ROLE -> entry.runtimeRole
                CatalogProperty.SOURCE_SET -> sourceSet
            }
            val matches = actual.equals(expectedValue, ignoreCase = true)
            return if (negated) !matches else matches
        }
    }

    data class AnyOf(val selectors: List<ModuleSelector>) : ModuleSelector {
        override fun isAllowed(entry: ModuleCatalogEntry, sourceSet: String): Boolean =
            selectors.any { it.isAllowed(entry, sourceSet) }
    }
}

internal data class LibraryPlacementRule(
    val name: String,
    val packagePrefixes: List<String>,
    val selector: ModuleSelector,
)

internal data class SourceFileImports(
    val relativeFilePath: String,
    val moduleName: String,
    val imports: List<String>,
    val sourceSet: String = "",
    val sourceText: String = "",
)

internal fun toSourceFileImports(relativeFilePath: String, text: String): SourceFileImports = SourceFileImports(
    relativeFilePath = relativeFilePath,
    moduleName = DomainConceptRegistry.moduleFromRelativePath(relativeFilePath),
    imports = SourceText.imports(text),
    sourceSet = LibraryPlacement.sourceSetFromRelativePath(relativeFilePath),
    sourceText = SourceText.normalized(text),
)

internal object LibraryPlacement {
    private const val MIN_TABLE_LINES = 3
    private const val EXPECTED_COLUMNS = 3
    private val SECTION_HEADING = Regex("""^###\s+Library\s+Placement\s+Rules\b""", RegexOption.IGNORE_CASE)
    private val ANY_HEADING = Regex("""^#{1,6}\s+""")
    private val SEPARATOR_CELL = Regex("""^:?-{3,}:?$""")
    private val SELECTOR_OR = Regex("""\s+or\s+""", RegexOption.IGNORE_CASE)
    private val PREDICATE_PATTERN = Regex(
        """^(Target|Role|SourceSet)\s*(=|!=)\s*([A-Za-z0-9_-]+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val SOURCE_SET_PATTERN = Regex("""(?:^|/)src/([^/]+)/""")
    private val COMMENTS_AND_STRINGS = Regex(
        """/\*[\s\S]*?\*/|//[^\r\n]*|\x22{3}[\s\S]*?\x22{3}|\x22(?:\\.|[^\x22\\])*\x22""",
    )

    fun parseRules(markdown: String): List<LibraryPlacementRule> {
        val lines = markdown.lines()
        val start = lines.indexOfFirst { SECTION_HEADING.containsMatchIn(it.trim()) }
        val tableLines = if (start in lines.indices) {
            lines.drop(start + 1)
                .takeWhile { !ANY_HEADING.containsMatchIn(it.trim()) }
                .filter { it.trim().startsWith("|") }
        } else {
            emptyList()
        }
        return if (tableLines.size < MIN_TABLE_LINES) emptyList() else tableLines.drop(1).mapNotNull(::parseRow)
    }

    fun validateRulesAgainstCatalog(
        rules: List<LibraryPlacementRule>,
        catalog: Map<String, ModuleCatalogEntry>,
    ): List<String> = rules.flatMap { rule ->
        explicitModules(rule.selector).filter { it !in catalog }.map { module ->
            "Library placement rule '${rule.name}' references unknown module '$module' (missing from Section 2.2)."
        }
    }

    fun evaluate(
        rules: List<LibraryPlacementRule>,
        catalog: Map<String, ModuleCatalogEntry>,
        files: List<SourceFileImports>,
    ): List<String> = files.flatMap { file ->
        val entry = catalog[file.moduleName]
        if (entry == null) {
            listOf("File '${file.relativeFilePath}' module '${file.moduleName}' is missing from Section 2.2 Catalog.")
        } else {
            val normalizedSource = SourceText.normalized(file.sourceText)
            val strippedCode = if (normalizedSource.isEmpty()) "" else stripNonCode(normalizedSource)
            rules.filterNot { it.selector.isAllowed(entry, file.sourceSet) }
                .flatMap { rule -> evaluateDisallowedRule(file, rule, strippedCode) }
        }
    }

    private fun evaluateDisallowedRule(
        file: SourceFileImports,
        rule: LibraryPlacementRule,
        strippedCode: String,
    ): List<String> = rule.packagePrefixes.mapNotNull { prefix ->
        val offendingImport = file.imports.firstOrNull { it.startsWith(prefix) }
        val hasQualified = offendingImport == null &&
            strippedCode.isNotEmpty() &&
            containsQualifiedReference(strippedCode, prefix)
        val detail = offendingImport ?: if (hasQualified) "fully-qualified '$prefix*'" else null
        detail?.let {
            "Rule '${rule.name}': module '${file.moduleName}' (${file.relativeFilePath}) " +
                "must not reference '$prefix' (found $it)."
        }
    }

    private fun stripNonCode(source: String): String =
        COMMENTS_AND_STRINGS.replace(source, " ")
            .lineSequence()
            .filterNot { it.trimStart().let { t -> t.startsWith("package ") || t.startsWith("import ") } }
            .joinToString("\n")

    private fun containsQualifiedReference(strippedCode: String, prefix: String): Boolean =
        Regex("""(?<![A-Za-z0-9_.])""" + Regex.escape(prefix) + """[A-Za-z_]""").containsMatchIn(strippedCode)

    private fun parseRow(line: String): LibraryPlacementRule? {
        val cells = line.trim().trim('|').split('|').map { it.trim() }
        if (cells.size < EXPECTED_COLUMNS || cells.all { SEPARATOR_CELL.matches(it) }) return null
        val name = cells[0].trim('`', '*', ' ')
        val prefixes = parseTokens(cells[1])
        require(name.isNotEmpty() && prefixes.isNotEmpty()) { "Malformed Library Placement Rules row: '$line'" }
        return LibraryPlacementRule(name = name, packagePrefixes = prefixes, selector = parseSelector(cells[2]))
    }

    private fun parseSelector(cell: String): ModuleSelector {
        val parts = cell.split(SELECTOR_OR).filter { it.isNotBlank() }
        return if (parts.size <= 1) {
            parseSingleSelector(cell)
        } else {
            ModuleSelector.AnyOf(parts.map(::parseSingleSelector))
        }
    }

    private fun parseSingleSelector(cell: String): ModuleSelector {
        val raw = cell.replace("`", "").trim()
        val predicateMatch = PREDICATE_PATTERN.matchEntire(raw)
        if (predicateMatch != null) {
            val property = when (predicateMatch.groupValues[1].lowercase()) {
                "target" -> CatalogProperty.TARGET
                "role" -> CatalogProperty.ROLE
                else -> CatalogProperty.SOURCE_SET
            }
            return ModuleSelector.CatalogPredicate(
                property = property,
                negated = predicateMatch.groupValues[2] == "!=",
                expectedValue = predicateMatch.groupValues[3],
            )
        }
        val tokens = parseTokens(cell)
        require(tokens.isNotEmpty() && tokens.all { it.startsWith(":") }) {
            "Unrecognized Library Placement Rules selector: '$raw'"
        }
        return ModuleSelector.ExplicitModules(tokens.toSet())
    }

    private fun parseTokens(cell: String): List<String> =
        cell.replace("`", "").split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun explicitModules(selector: ModuleSelector): Set<String> = when (selector) {
        is ModuleSelector.ExplicitModules -> selector.modules
        is ModuleSelector.AnyOf -> selector.selectors.flatMap(::explicitModules).toSet()
        is ModuleSelector.CatalogPredicate -> emptySet()
    }

    fun sourceSetFromRelativePath(relativeFilePath: String): String =
        SOURCE_SET_PATTERN.find(relativeFilePath)?.groupValues?.get(1).orEmpty()
}
