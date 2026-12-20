plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ddiary.app.full"

    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.ddiary.full"
        minSdk {
            version = release(26)
        }
        targetSdk {
            version = release(36)
        }
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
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
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("io.ktor:ktor-client-android:3.4.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation(project(":calibration"))
    implementation(project(":cgm-direct"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:domain"))
    implementation(project(":data-f"))
    implementation(project(":diary"))
    implementation(project(":food:openfoodfacts"))
    implementation(project(":forecast"))
    implementation(project(":ingest:healthconnect"))
    implementation(project(":ingest:local-events"))
    implementation(project(":llm"))
    implementation(project(":llm:openai-compat"))
    implementation(project(":meal-ai"))
    implementation(project(":model"))
    implementation(project(":insights"))
    implementation(project(":platform:background"))
    implementation(project(":platform:keystore"))
    implementation(project(":platform:logging"))
    implementation(project(":platform:nfc-pen"))
    implementation(project(":platform:watch-server"))
    implementation(project(":platform:widget"))
    implementation(project(":ui-core"))
    implementation(project(":ui-full"))
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.4.21")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
