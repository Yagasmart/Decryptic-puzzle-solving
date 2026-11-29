import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "dev.decryptic"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.decryptic"
        // 26 = Android 8.0: java.time (used by the Anthropic SDK) without desugaring.
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    // As in AshdodTV: a dedicated key for sideloading, kept in the project so that every build (debug or
    // release, from any machine) can update an already installed copy on the TV without uninstalling.
    // It is NOT meant for publishing to an app store.
    signingConfigs {
        create("sideload") {
            storeFile = rootProject.file("keystore/sideload.jks")
            storePassword = "removed"
            keyAlias = "sideload"
            keyPassword = "removed"
        }
    }

    buildTypes {
        release {
            // The Anthropic SDK relies on Jackson reflection; keep the release build unshrunk.
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("sideload")
        }
        debug {
            signingConfig = signingConfigs.getByName("sideload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.md",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all {
                // Screenshot tests write PNGs of the phone and TV layouts here for review.
                it.systemProperty("roborazzi.test.record", "true")
                it.systemProperty("decryptic.screenshots", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
                it.maxHeapSize = "3g"
            }
        }
    }
    lint {
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // Reads the Hebrew clue text from the puzzle image.
    implementation("com.anthropic:anthropic-java:3.14.0")
    // QR code for the "send from phone" page on TV.
    implementation("com.google.zxing:core:3.5.3")
    // On-device OCR (Tesseract 5.4.1) for reading Hebrew clues without an API key. The Hebrew model
    // (tessdata_best heb.traineddata, Apache-2.0) is in assets/tessdata.
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.8.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
