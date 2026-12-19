plugins {
    id("com.android.library")
}

android {
    namespace = "com.ddiary.platform.background"

    compileSdk {
        version = release(36)
    }

    defaultConfig {
        minSdk {
            version = release(26)
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation("androidx.core:core:1.16.0")
    constraints {
        // Lifts core's transitive collection, lifecycle and coroutines-android to versions already verified.
        implementation("androidx.collection:collection:1.5.0")
        implementation("androidx.lifecycle:lifecycle-common:2.9.4")
        implementation("androidx.lifecycle:lifecycle-runtime:2.9.4")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    }
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.4.21")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
