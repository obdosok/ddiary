import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension

buildscript {
    dependencies {
        constraints {
            // The Kover plugin brings FreeMarker 2.3.32 (GHSA-27j2-h3m2-8237); 2.3.35 is the fixed release (D220).
            classpath("org.freemarker:freemarker:2.3.35")
        }
    }
}

plugins {
    kotlin("multiplatform") version "2.4.21" apply false
    kotlin("jvm") version "2.4.21" apply false
    kotlin("plugin.serialization") version "2.4.21" apply false
    id("com.android.application") version "9.2.1" apply false
    id("com.android.library") version "9.2.1" apply false
    id("com.android.kotlin.multiplatform.library") version "9.2.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("app.cash.sqldelight") version "2.4.1" apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8" apply false
    id("org.jetbrains.kotlinx.kover") version "0.9.11" apply false
}

apply(from = "gradle/module-graph-check.gradle.kts")

subprojects {
    // Kover measures JVM test coverage as a CI report only, with no threshold (D220).
    plugins.withId("org.jetbrains.kotlin.multiplatform") {
        apply(plugin = "io.gitlab.arturbosch.detekt")
        apply(plugin = "org.jetbrains.kotlinx.kover")
    }
    plugins.withId("org.jetbrains.kotlin.jvm") {
        apply(plugin = "io.gitlab.arturbosch.detekt")
        apply(plugin = "org.jetbrains.kotlinx.kover")
    }
    plugins.withId("org.jetbrains.kotlin.android") {
        apply(plugin = "io.gitlab.arturbosch.detekt")
    }
    // AGP 9 built-in Kotlin replaces the kotlin-android plugin id (journal D54, T11.7).
    plugins.withId("com.android.application") {
        apply(plugin = "io.gitlab.arturbosch.detekt")
    }
    plugins.withId("com.android.library") {
        apply(plugin = "io.gitlab.arturbosch.detekt")
        apply(plugin = "org.jetbrains.kotlinx.kover")
    }

    plugins.withId("org.jetbrains.kotlinx.kover") {
        afterEvaluate {
            tasks.register("coverageReport") {
                group = "verification"
                description = "Logs coverage and writes the HTML report: the debug variant on Android, all code elsewhere."
                dependsOn(
                    if (tasks.findByName("koverLogDebug") != null) {
                        listOf("koverLogDebug", "koverHtmlReportDebug")
                    } else {
                        listOf("koverLog", "koverHtmlReport")
                    },
                )
            }
        }
    }

    plugins.withId("io.gitlab.arturbosch.detekt") {
        extensions.configure<DetektExtension> {
            buildUponDefaultConfig = true
            allRules = false
            config.setFrom(rootProject.file("config/detekt/detekt.yml"))
            source.setFrom(
                "src/commonMain/kotlin",
                "src/commonTest/kotlin",
                "src/jvmMain/kotlin",
                "src/jvmTest/kotlin",
                "src/androidMain/kotlin",
                "src/androidTest/kotlin",
                "src/main/kotlin",
                "src/test/kotlin",
            )
        }

        afterEvaluate {
            tasks.withType<Detekt>().configureEach {
                // detektJvmMain and detektAndroidMain share the "main" compilation name, so report
                // files would otherwise overwrite each other (T03.13).
                reports {
                    html.outputLocation.set(layout.buildDirectory.file("reports/detekt/$name.html"))
                    xml.outputLocation.set(layout.buildDirectory.file("reports/detekt/$name.xml"))
                    txt.outputLocation.set(layout.buildDirectory.file("reports/detekt/$name.txt"))
                    sarif.outputLocation.set(layout.buildDirectory.file("reports/detekt/$name.sarif"))
                    md.outputLocation.set(layout.buildDirectory.file("reports/detekt/$name.md"))
                }
                if (name == "detektJvmMain") {
                    source(files("src/commonMain/kotlin", "src/jvmMain/kotlin"))
                } else if (name == "detektJvmTest") {
                    source(files("src/commonTest/kotlin", "src/jvmTest/kotlin"))
                } else if (name == "detektAndroidMain") {
                    source(files("src/androidMain/kotlin"))
                }
            }

            tasks.register("detektAll") {
                group = "verification"
                description = "Runs detekt static analysis (with type resolution where available) on all source sets."
                val typeResolvedTasks = listOf(
                    "detektJvmMain",
                    "detektJvmTest",
                    "detektAndroidMain",
                    "detektMain",
                    "detektTest",
                )
                    .mapNotNull { tasks.findByName(it) }
                if (typeResolvedTasks.isNotEmpty()) {
                    dependsOn(typeResolvedTasks)
                } else {
                    dependsOn(tasks.named("detekt"))
                }
            }
        }
    }
}
