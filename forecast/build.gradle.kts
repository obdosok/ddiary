import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    android {
        namespace = "com.ddiary.forecast"
        compileSdk = 36
        minSdk = 26
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:common"))
            implementation(project(":core:domain"))
            implementation(project(":model"))
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Dev command, never part of an app: `./gradlew :forecast:runBacktest --args="--readings r.csv ..."` (T09.14).
tasks.register<JavaExec>("runBacktest") {
    group = "application"
    description = "Runs the forecast backtest CLI on exported CSV files and prints aggregates only."
    val jvmCompilation = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmCompilation.compileTaskProvider)
    classpath(jvmCompilation.output.allOutputs, jvmCompilation.runtimeDependencyFiles)
    mainClass.set("com.ddiary.forecast.cli.BacktestCli")
}
