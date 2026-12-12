package com.ddiary.arch

import java.io.File

internal data class ModuleCatalogEntry(
    val module: String,
    val level: String,
    val target: String,
    val component: String,
    val runtimeRole: String,
    val allowedDependencies: Set<String>,
)

internal object ModuleCatalog {
    private const val MIN_TABLE_LINES = 3
    private const val EXPECTED_COLUMNS = 7
    private const val COMPONENT_COL = 3
    private const val ROLE_COL = 4
    private const val ALLOWED_DEPS_COL = 5
    private val SECTION_HEADING = Regex("""^###\s+2\.2\.\s+Module\s+Catalog\b""", RegexOption.IGNORE_CASE)
    private val ANY_HEADING = Regex("""^#{1,6}\s+""")
    private val SEPARATOR_CELL = Regex("""^:?-{3,}:?$""")

    fun parse(markdown: String): Map<String, ModuleCatalogEntry> {
        val lines = markdown.lines()
        val start = lines.indexOfFirst { SECTION_HEADING.containsMatchIn(it.trim()) }
        val table = if (start in lines.indices) {
            lines.drop(start + 1)
                .takeWhile { !ANY_HEADING.containsMatchIn(it.trim()) }
                .filter { it.trim().startsWith("|") }
        } else {
            emptyList()
        }
        return if (table.size < MIN_TABLE_LINES) {
            emptyMap()
        } else {
            table.drop(1).mapNotNull(::parseRow).associateBy { it.module }
        }
    }

    private fun parseRow(line: String): ModuleCatalogEntry? {
        val cells = line.trim().trim('|').split('|').map { it.trim() }
        val valid = cells.size >= EXPECTED_COLUMNS && !cells.all { SEPARATOR_CELL.matches(it) }
        val module = if (valid) cells[0].trim('`', ' ') else ""
        return if (module.startsWith(":")) {
            ModuleCatalogEntry(
                module = module,
                level = cells[1].trim('`', '*', ' '),
                target = cells[2].trim('`', '*', ' '),
                component = cells[COMPONENT_COL].trim('`', ' '),
                runtimeRole = cells[ROLE_COL].trim('`', ' '),
                allowedDependencies = parseAllowedDeps(cells[ALLOWED_DEPS_COL]),
            )
        } else {
            null
        }
    }

    private fun parseAllowedDeps(cell: String): Set<String> {
        val raw = cell.replace("`", "").trim()
        return if (raw.isEmpty() || raw.equals("none", ignoreCase = true)) {
            emptySet()
        } else {
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }
    }
}

internal object ModuleDependencyCheck {
    private const val LEVEL_A = "A"
    private const val LEVEL_B = "B"
    private const val LEVEL_F = "F"
    private const val LEVEL_APP_STORE = "App (A)"
    private const val LEVEL_DEV = "Dev"

    fun parseGraphSnapshot(snapshot: String): Map<String, Set<String>> = buildMap {
        for (rawLine in snapshot.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val sepIdx = line.indexOf('=')
            require(sepIdx > 0) { "Malformed module graph snapshot line: '$line'" }
            val module = line.substring(0, sepIdx).trim()
            val depsPart = line.substring(sepIdx + 1).trim()
            val deps = if (depsPart.isEmpty()) {
                emptySet()
            } else {
                depsPart.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            }
            put(module, deps)
        }
    }

    fun expandAllowedDependencies(
        entry: ModuleCatalogEntry,
        catalog: Map<String, ModuleCatalogEntry>,
    ): Set<String> = buildSet {
        for (spec in entry.allowedDependencies) {
            when (spec) {
                "Level A" -> addAll(catalog.values.filter { it.level == LEVEL_A }.map { it.module })
                "Level B" -> addAll(catalog.values.filter { it.level == LEVEL_B }.map { it.module })
                "Level F" -> addAll(catalog.values.filter { it.level == LEVEL_F }.map { it.module })
                else -> add(spec)
            }
        }
        remove(entry.module)
    }

    fun evaluate(
        catalog: Map<String, ModuleCatalogEntry>,
        graph: Map<String, Set<String>>,
    ): List<String> = buildList {
        for ((module, directDeps) in graph) {
            val entry = catalog[module]
            if (entry == null) {
                add("Module '$module' is included in Gradle but missing from Section 2.2 Module Catalog.")
                continue
            }
            addAll(checkDirectDependencies(entry, directDeps, catalog))
            addAll(checkTransitiveBoundaries(entry, catalog, graph))
        }
    }

    private fun checkDirectDependencies(
        entry: ModuleCatalogEntry,
        directDeps: Set<String>,
        catalog: Map<String, ModuleCatalogEntry>,
    ): List<String> = buildList {
        val allowed = expandAllowedDependencies(entry, catalog)
        for (dep in directDeps) {
            val depEntry = catalog[dep]
            if (depEntry == null) {
                add("Module '${entry.module}' depends on '$dep', missing from Section 2.2 Module Catalog.")
                continue
            }
            if (dep !in allowed) {
                val allowedLabel = entry.allowedDependencies.ifEmpty { setOf("none") }
                add("Module '${entry.module}' has unlisted project dependency '$dep' (allowed: $allowedLabel).")
            }
            if (entry.level != LEVEL_DEV && depEntry.level == LEVEL_DEV) {
                add("Module '${entry.module}' (Level ${entry.level}) must not depend on Dev module '$dep'.")
            }
        }
    }

    private fun checkTransitiveBoundaries(
        entry: ModuleCatalogEntry,
        catalog: Map<String, ModuleCatalogEntry>,
        graph: Map<String, Set<String>>,
    ): List<String> {
        val forbidden = forbiddenLevels(entry.level)
        if (forbidden.isEmpty()) return emptyList()
        return reachablePaths(entry.module, graph).mapNotNull { (target, chain) ->
            val targetLevel = catalog[target]?.level
            if (targetLevel != null && targetLevel in forbidden) {
                "Module '${entry.module}' (Level ${entry.level}) reaches Level $targetLevel '$target' via " +
                    "${chain.joinToString(" -> ")}."
            } else {
                null
            }
        }
    }

    private fun forbiddenLevels(level: String): Set<String> = when (level) {
        LEVEL_A, LEVEL_APP_STORE -> setOf(LEVEL_B, LEVEL_F, LEVEL_DEV)
        LEVEL_B -> setOf(LEVEL_F, LEVEL_DEV)
        LEVEL_DEV -> setOf(LEVEL_B, LEVEL_F)
        else -> setOf(LEVEL_DEV)
    }

    private fun reachablePaths(start: String, graph: Map<String, Set<String>>): Map<String, List<String>> {
        val paths = linkedMapOf<String, List<String>>()
        val queue = ArrayDeque(listOf(listOf(start)))
        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            for (next in graph[path.last()].orEmpty()) {
                if (next != start && next !in paths) {
                    val nextPath = path + next
                    paths[next] = nextPath
                    queue.add(nextPath)
                }
            }
        }
        return paths
    }
}

fun main(args: Array<String>) {
    require(args.size == 2) { "Usage: <architecture.md> <module-graph-snapshot.txt>" }
    val catalog = ModuleCatalog.parse(File(args[0]).readText())
    check(catalog.isNotEmpty()) { "Could not parse Section 2.2 Module Catalog from ${args[0]}." }
    val graph = ModuleDependencyCheck.parseGraphSnapshot(File(args[1]).readText())
    val violations = ModuleDependencyCheck.evaluate(catalog, graph)
    check(violations.isEmpty()) {
        "Module dependency fitness check failed (${violations.size} violation(s)):\n" +
            violations.joinToString("\n") { " - $it" }
    }
}
