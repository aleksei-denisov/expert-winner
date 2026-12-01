import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Pin the Kotlin JVM target so the build works on any Gradle JDK (17, 21, ...):
// Java is pinned to 17 via compileOptions, Kotlin must match or AGP fails with
// "Inconsistent JVM-target compatibility".
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Stable signing: if mobile/signing.properties exists (local, git-ignored; CI writes it
// from secrets), debug and release builds are signed with the same key, so each new build
// installs over the previous one. Without it, debug falls back to the per-machine key.
val signingProps = Properties().apply {
    val f = rootProject.file("signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasStableKey = signingProps.getProperty("storeFile") != null &&
    file(signingProps.getProperty("storeFile")).exists()

android {
    namespace = "app.homemeters.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.homemeters"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (hasStableKey) {
            create("homeMeters") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            if (hasStableKey) signingConfig = signingConfigs.getByName("homeMeters")
        }
        release {
            isMinifyEnabled = false
            if (hasStableKey) signingConfig = signingConfigs.getByName("homeMeters")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.multiplatform.settings)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
}
