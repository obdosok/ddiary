import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation("com.lemonappdev:konsist:0.18.0")
        }
    }
}

// Re-run Konsist whenever any inspected module's Kotlin sources change (see docs/architecture.md Section 6).
tasks.named<Test>("jvmTest") {
    inputs.files(
        rootProject.subprojects
            .filter { it.path != project.path }
            .map { subproject -> subproject.fileTree("src") { include("**/*.kt") } },
    ).withPropertyName("inspectedModuleKotlinSources")
    inputs.file(rootProject.file("docs/specs/0001-core-domain.md"))
        .withPropertyName("domainConceptRegistrySpec")
    inputs.file(rootProject.file("docs/architecture.md"))
        .withPropertyName("architectureModuleCatalog")
    inputs.file(rootProject.file("app-store/src/main/AndroidManifest.xml"))
        .withPropertyName("appStoreManifest")
    inputs.file(rootProject.file("app-full/src/main/AndroidManifest.xml"))
        .withPropertyName("appFullManifest")
}
