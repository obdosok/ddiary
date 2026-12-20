plugins {
    id("com.android.library")
}

android {
    namespace = "com.ddiary.ingest.healthconnect"

    compileSdk {
        version = release(36)
    }

    defaultConfig {
        minSdk {
            version = release(26)
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:common"))
    implementation("androidx.health.connect:connect-client:1.1.0")
    constraints {
        implementation("com.google.guava:guava:33.7.2-android") {
            because("connect-client brings guava 31.1-android via kotlinx-coroutines-guava (GHSA-xxph-c9ww-hj94, fixed in 33.7.2)")
        }
    }
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.4.21")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}
