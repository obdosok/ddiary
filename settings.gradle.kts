pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ddiary"
include(":core:common")
include(":core:domain")
include(":meal-ai")
include(":meal-ai:openai-compat")
include(":tools:meal-ai-cli")
include(":arch-test")
