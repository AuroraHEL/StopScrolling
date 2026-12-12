plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.stopscrolling"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.stopscrolling"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // Jetpack Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)

    // Android Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // US-03: Capability Preferences Storage
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // US-06: ViewModel and Coroutines
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")

    // Unit Tests
    testImplementation(libs.junit)

    // US-08: ViewModel Unit Testing
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")

    // US-08: Mocking repositories
    testImplementation("org.mockito:mockito-core:5.18.0")

    // Android Tests
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    // PC-04: Automated Accessibility Testing
    // The dependency version is managed by the Compose BOM.
    androidTestImplementation(libs.androidx.compose.ui.test.accessibility)

    // PC-04: Align shared dependencies between the debug app and Android tests.
    // Accessibility testing and Room testing introduce transitive dependency
    // version conflicts involving Concurrent Futures, Kotlinx Serialization,
    // Guava, Error Prone annotations, and Checker Qual.
    // Align these versions to prevent Android test dependency resolution failures.
    // Keep the alignment debug-only to avoid affecting release dependencies.
    debugImplementation("androidx.concurrent:concurrent-futures:1.2.0")
    debugImplementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
    debugImplementation(platform("org.jetbrains.kotlinx:kotlinx-serialization-bom:1.8.1"))
    debugImplementation("com.google.guava:guava:31.0.1-android")
    debugImplementation("com.google.errorprone:error_prone_annotations:2.30.0")
    debugImplementation("org.checkerframework:checker-qual:3.22.1")

    // Debug
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Room Database
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material.icons.core)

    // US-08: DAO Testing
    androidTestImplementation("androidx.room:room-testing:2.8.4")
    androidTestImplementation("androidx.test:core:1.7.0")
}
