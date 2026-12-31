import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// What `scripts/mobile android target/mobile-android` writes at the root of the repository.
val core = rootDir.resolve("../target/mobile-android")

// Where the release key and its passwords are, which are never part of the repository. Without the
// file a release build comes out unsigned.
val signing = File(
    System.getenv("HARMONICA_SIGNING")
        ?: "${System.getProperty("user.home")}/.config/harmonica/signing.properties",
)

// The licences of the core and the icons. Those of the Android libraries come in on their own.
val notices = tasks.register<Sync>("notices") {
    from(core.resolve("crates.json"))
    from(rootDir.resolve("../COPYING"))
    from(rootDir.resolve("licenses"))
    into(layout.buildDirectory.dir("notices/licenses"))
}

android {
    namespace = "app.harmonica"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.harmonica"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "0.4.0-alpha"
        ndk { abiFilters += "arm64-v8a" }
    }

    if (signing.isFile) {
        val keys = Properties().apply { signing.inputStream().use(::load) }
        signingConfigs.create("release") {
            storeFile = File(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
    }

    buildTypes {
        // A debug build installs beside a release.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release { signingConfig = signingConfigs.findByName("release") }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets.getByName("main") {
        kotlin.directories += core.resolve("bindings").path
        jniLibs.directories += core.resolve("jniLibs").path
        assets.directories += layout.buildDirectory.dir("notices").get().asFile.path
    }
}

tasks.named("preBuild") { dependsOn(notices) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.browser:browser:1.10.0")
    // Runs a script ahead of those of a page.
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    // UniFFI's Kotlin calls the core through JNA.
    implementation("net.java.dev.jna:jna:5.19.1@aar")
}
