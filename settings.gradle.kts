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
include(":core:data")
include(":data-f")
include(":calibration")
include(":model")
include(":forecast")
include(":diary")
include(":insights")
include(":app-store")
include(":app-full")
include(":llm")
include(":llm:openai-compat")
include(":food:openfoodfacts")
include(":meal-ai")
include(":ingest:local-events")
include(":ingest:healthconnect")
include(":tools:meal-ai-cli")
include(":platform:background")
include(":platform:keystore")
include(":platform:logging")
include(":cgm-direct")
include(":platform:nfc-pen")
include(":platform:watch-server")
include(":platform:widget")
include(":ui-core")
include(":ui-full")
include(":arch-test")
