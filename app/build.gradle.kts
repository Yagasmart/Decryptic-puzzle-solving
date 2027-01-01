import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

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
        versionCode = 2
        versionName = "1.1"
    }

    // No signing key is in the repo; both are optional files on the building machine, git-ignored:
    // - release.properties: the private key published APKs are signed with (see the README).
    // - keystore/sideload.properties: a development key, so builds from any of your machines update an
    //   installed copy in place.
    // Without them (e.g. a fresh clone), debug builds use Android's own debug key and release builds
    // come out unsigned.
    fun localProperties(path: String) = rootProject.file(path).takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }
    }
    val releaseSigning = localProperties("release.properties")
    val sideloadSigning = localProperties("keystore/sideload.properties")
    signingConfigs {
        if (sideloadSigning != null) {
            create("sideload") {
                storeFile = rootProject.file(sideloadSigning.getProperty("storeFile"))
                storePassword = sideloadSigning.getProperty("storePassword")
                keyAlias = sideloadSigning.getProperty("keyAlias")
                keyPassword = sideloadSigning.getProperty("keyPassword")
            }
        }
        if (releaseSigning != null) {
            create("release") {
                storeFile = file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8: drops unused code (most of the Anthropic SDK and its dependencies) and resources. The
            // libraries' own rules plus proguard-rules.pro keep what is used by reflection or native code.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = when {
                releaseSigning != null -> signingConfigs.getByName("release")
                sideloadSigning != null -> signingConfigs.getByName("sideload")
                else -> null
            }
        }
        debug {
            if (sideloadSigning != null) signingConfig = signingConfigs.getByName("sideload")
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
                // GraalVM native-image config (the Anthropic SDK's, 4 MB): of no use on Android.
                "META-INF/native-image/**",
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
