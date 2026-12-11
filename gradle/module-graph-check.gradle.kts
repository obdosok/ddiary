import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction

abstract class CheckModuleDependenciesTask : DefaultTask() {
    @get:InputFile abstract val architectureFile: RegularFileProperty
    @get:Input abstract val moduleDependencies: MapProperty<String, List<String>>
    private data class CatalogRow(val module: String, val level: String, val allowed: Set<String>)

    @TaskAction
    fun verify() {
        val catalog = parseCatalog(architectureFile.get().asFile.readText())
        if (catalog.isEmpty()) throw GradleException("Could not parse Section 2.2 Module Catalog from docs/architecture.md.")
        val violations = evaluateGraph(catalog, moduleDependencies.get().mapValues { it.value.toSet() })
        if (violations.isNotEmpty()) {
            throw GradleException("Module dependency check failed (${violations.size}):\n" + violations.joinToString("\n") { " - $it" })
        }
    }

    private fun parseCatalog(markdown: String): Map<String, CatalogRow> {
        val lines = markdown.lines()
        val start = lines.indexOfFirst { Regex("""^###\s+2\.2\.\s+Module\s+Catalog\b""", RegexOption.IGNORE_CASE).containsMatchIn(it.trim()) }
        val table = if (start == -1) emptyList() else lines.drop(start + 1).takeWhile { !Regex("""^#{1,6}\s+""").containsMatchIn(it.trim()) }.filter { it.trim().startsWith("|") }
        return if (table.size < 3) emptyMap() else table.drop(1).mapNotNull(::parseRow).associateBy { it.module }
    }

    private fun parseRow(line: String): CatalogRow? {
        val cells = line.trim().trim('|').split('|').map { it.trim() }
        if (cells.size < 7 || cells.all { Regex("""^:?-{3,}:?$""").matches(it) }) return null
        val module = cells[0].trim('`', ' ')
        if (!module.startsWith(":")) return null
        val raw = cells[5].replace("`", "").trim()
        val allowed = if (raw.isEmpty() || raw.equals("none", ignoreCase = true)) emptySet()
        else raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return CatalogRow(module, cells[1].trim('`', '*', ' '), allowed)
    }

    private fun expandAllowed(row: CatalogRow, catalog: Map<String, CatalogRow>): Set<String> = buildSet {
        for (spec in row.allowed) when (spec) {
            "Level A" -> addAll(catalog.values.filter { it.level == "A" }.map { it.module })
            "Level B" -> addAll(catalog.values.filter { it.level == "B" }.map { it.module })
            "Level F" -> addAll(catalog.values.filter { it.level == "F" }.map { it.module })
            else -> add(spec)
        }
        remove(row.module)
    }

    private fun evaluateGraph(catalog: Map<String, CatalogRow>, graph: Map<String, Set<String>>): List<String> = buildList {
        for ((module, deps) in graph) {
            val row = catalog[module] ?: run {
                add("Module '$module' is included in Gradle but missing from docs/architecture.md Section 2.2 Module Catalog.")
                continue
            }
            addAll(checkDirect(row, deps, catalog))
            addAll(checkTransitive(row, catalog, graph))
        }
    }

    private fun checkDirect(row: CatalogRow, deps: Set<String>, catalog: Map<String, CatalogRow>): List<String> = buildList {
        val allowed = expandAllowed(row, catalog)
        for (dep in deps) {
            val depRow = catalog[dep]
            if (depRow == null) add("Module '${row.module}' depends on '$dep', missing from Section 2.2 Module Catalog.")
            else {
                if (dep !in allowed) add("Module '${row.module}' has unlisted project dependency '$dep' (allowed: ${row.allowed.ifEmpty { setOf("none") }}).")
                if (row.level != "Dev" && depRow.level == "Dev") add("Module '${row.module}' (Level ${row.level}) must not depend on Dev module '$dep'.")
            }
        }
    }

    private fun checkTransitive(row: CatalogRow, catalog: Map<String, CatalogRow>, graph: Map<String, Set<String>>): List<String> {
        val forbidden = when (row.level) {
            "A", "App (A)" -> setOf("B", "F", "Dev")
            "B" -> setOf("F", "Dev")
            "Dev" -> emptySet()
            else -> setOf("Dev")
        }
        if (forbidden.isEmpty()) return emptyList()
        return reachablePaths(row.module, graph).mapNotNull { (target, chain) ->
            catalog[target]?.level?.takeIf { it in forbidden }?.let { lvl ->
                "Module '${row.module}' (Level ${row.level}) reaches forbidden Level $lvl '$target' via ${chain.joinToString(" -> ")}."
            }
        }
    }

    private fun reachablePaths(start: String, graph: Map<String, Set<String>>): Map<String, List<String>> {
        val paths = linkedMapOf<String, List<String>>()
        val queue = ArrayDeque(listOf(listOf(start)))
        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            for (next in graph[path.last()].orEmpty()) if (next != start && next !in paths) {
                paths[next] = path + next; queue.add(path + next)
            }
        }
        return paths
    }
}

val checkModuleDependencies = tasks.register<CheckModuleDependenciesTask>("checkModuleDependencies") {
    group = "verification"
    description = "Verifies included Gradle subprojects and project(...) dependencies against docs/architecture.md Section 2.2."
    architectureFile.set(rootProject.layout.projectDirectory.file("docs/architecture.md"))
}

gradle.projectsEvaluated {
    val edges = linkedMapOf<String, List<String>>()
    for (sub in rootProject.subprojects.sortedBy { it.path }) {
        if (!sub.buildFile.exists() && sub.childProjects.isNotEmpty()) continue
        edges[sub.path] = sub.configurations.flatMap { it.dependencies.withType(ProjectDependency::class.java) }
            .map { it.path }.filter { it != sub.path }.toSortedSet().toList()
    }
    checkModuleDependencies.configure { moduleDependencies.set(edges) }
}
