import org.gradle.api.DefaultTask
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

abstract class WriteModuleGraphTask : DefaultTask() {
    @get:Input
    abstract val moduleDependencies: MapProperty<String, List<String>>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun writeSnapshot() {
        val out = outputFile.get().asFile
        out.parentFile.mkdirs()
        val content = moduleDependencies.get().toSortedMap().entries.joinToString("\n") { (module, deps) ->
            "$module=${deps.joinToString(",")}"
        }
        out.writeText(content)
    }
}

val moduleGraphSnapshot = rootProject.layout.buildDirectory.file("reports/module-graph/dependencies.txt")
val architectureCatalogFile = rootProject.layout.projectDirectory.file("docs/architecture.md")

val writeModuleDependencyGraph = tasks.register<WriteModuleGraphTask>("writeModuleDependencyGraph") {
    outputFile.set(moduleGraphSnapshot)
}

// The root project's own resolvable configuration: resolving :arch-test's classpath directly is
// not allowed with org.gradle.parallel (D163).
val archTestRuntime = configurations.create("archTestRuntime") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies {
    add(archTestRuntime.name, project(mapOf("path" to ":arch-test", "configuration" to "jvmRuntimeElements")))
}

// Single source of truth: delegates parsing & validation to :arch-test's ModuleCatalogKt (T02.2).
val checkModuleDependencies = tasks.register<JavaExec>("checkModuleDependencies") {
    group = "verification"
    description = "Verifies included Gradle subprojects and project(...) dependencies against docs/architecture.md Section 2.2."
    dependsOn(writeModuleDependencyGraph)
    classpath(archTestRuntime)
    mainClass.set("com.ddiary.arch.ModuleCatalogKt")
    inputs.file(architectureCatalogFile).withPropertyName("architectureCatalog")
    inputs.file(moduleGraphSnapshot).withPropertyName("moduleGraphSnapshot")
    args(architectureCatalogFile.asFile.path, moduleGraphSnapshot.get().asFile.path)
}

gradle.projectsEvaluated {
    val edges = linkedMapOf<String, List<String>>()
    for (sub in rootProject.subprojects.sortedBy { it.path }) {
        if (!sub.buildFile.exists() && sub.childProjects.isNotEmpty()) continue
        edges[sub.path] = sub.configurations
            .flatMap { it.dependencies.withType(ProjectDependency::class.java) }
            .map { it.path }
            .filter { it != sub.path }
            .toSortedSet()
            .toList()
    }
    writeModuleDependencyGraph.configure {
        moduleDependencies.set(edges)
    }
}
