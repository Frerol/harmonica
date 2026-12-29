plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// What `scripts/mobile android target/mobile-android` writes at the root of the repository.
val core = rootDir.resolve("../target/mobile-android")

android {
    namespace = "app.harmonica"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.harmonica"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildFeatures { compose = true }

    sourceSets.getByName("main") {
        kotlin.directories += core.resolve("bindings").path
        jniLibs.directories += core.resolve("jniLibs").path
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.browser:browser:1.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    // UniFFI's Kotlin calls the core through JNA.
    implementation("net.java.dev.jna:jna:5.19.1@aar")
}
