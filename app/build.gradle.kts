import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val appVersion: String = providers.gradleProperty("APP_VERSION_NAME").get()
val (vMajor, vMinor, vPatch) = appVersion.split(".").map { it.toInt() }

// Optional release signing. keystore.properties is git-ignored and never committed.
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

// Output: app/build/outputs/apk/release/handwriting-flashcards-v<version>-release.apk
base { archivesName.set("handwriting-flashcards-v$appVersion") }

android {
    namespace = "app.handwritingflashcards"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.handwritingflashcards"
        minSdk = 26
        targetSdk = 34
        versionCode = vMajor * 10000 + vMinor * 100 + vPatch
        versionName = appVersion
        // Boox devices are arm64; shipping x86/armeabi native libs bloats
        // the APK and the Boox installer hangs extracting them.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        // Shared debug key (committed base64, decoded at build time) so
        // every CI test build has the same signature and installs over
        // the previous one. Debug only — never used for releases.
        getByName("debug") {
            val decoded = layout.buildDirectory.file("debug.keystore").get().asFile
            if (!decoded.exists()) {
                decoded.parentFile.mkdirs()
                decoded.writeBytes(
                    Base64.getMimeDecoder()
                        .decode(file("debug.keystore.b64").readText())
                )
            }
            storeFile = decoded
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Test builds are release-like (minified, optimized, not debuggable)
        // so they install fast on Boox; signed with the shared debug key.
        debug {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }

    packaging {
        // Onyx pen/pennative AARs each ship a different libc++_shared.so.
        jniLibs.pickFirsts += "lib/*/libc++_shared.so"
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// Onyx SDK POMs drag in legacy com.android.support artifacts whose classes
// duplicate AndroidX core; the pen/EPD path does not need them.
configurations.all {
    exclude(group = "com.android.support")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.2")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Onyx (Boox) raw-ink SDK; runtime-detected, app still works off Boox.
    implementation("com.onyx.android.sdk:onyxsdk-pen:1.5.9")
    implementation("com.onyx.android.sdk:onyxsdk-device:1.3.7")
    implementation("com.onyx.android.sdk:onyxsdk-base:1.8.10")
    // Onyx SDK reflects into EPD framework APIs and silently no-ops
    // when a lookup fails; lift hidden-API restrictions at startup.
    // 4.3, not 6.2: 6.2's AAR metadata requires compileSdk 37.
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")

    testImplementation("junit:junit:4.13.2")
}
