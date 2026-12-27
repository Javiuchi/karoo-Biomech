import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystoreB64: String? = System.getenv("KEYSTORE_BASE64")?.takeIf { it.isNotBlank() }

android {
    namespace = "es.dinamicas.karoo.v2"
    compileSdk = 34

    defaultConfig {
        applicationId = "es.dinamicas.karoo.v2"
        minSdk = 26
        targetSdk = 34
        versionCode = 2000 + (System.getenv("BUILD_NUMBER")?.toIntOrNull() ?: 0)
        versionName = System.getenv("RELEASE_VERSION")?.takeIf { it.isNotBlank() } ?: "2.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    base {
        archivesName.set("Karoo-Biomech")
    }

    signingConfigs {
        if (keystoreB64 != null) {
            create("release") {
                val file = File.createTempFile("dinamicas_v2", ".jks")
                file.writeBytes(Base64.getDecoder().decode(keystoreB64))
                storeFile = file
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keystoreB64 != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        buildConfig = true
    }
    lint {
        disable += "ExpiredTargetSdkVersion"
        abortOnError = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("io.hammerhead:karoo-ext:1.1.9")
    implementation(files("libs/android_antlib_4-16-0.aar"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.jakewharton.timber:timber:5.0.1")
    testImplementation("junit:junit:4.13.2")
}

val copyDebugApk = tasks.register<Copy>("copyDebugApkAsKarooBiomech") {
    from(layout.buildDirectory.dir("outputs/apk/debug"))
    include("*.apk")
    into(layout.buildDirectory.dir("outputs/apk/final"))
    rename { "Karoo-Biomech.apk" }
}

val copyReleaseApk = tasks.register<Copy>("copyReleaseApkAsKarooBiomech") {
    from(layout.buildDirectory.dir("outputs/apk/release"))
    include("*.apk")
    into(layout.buildDirectory.dir("outputs/apk/final"))
    rename { "Karoo-Biomech.apk" }
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
    finalizedBy(copyDebugApk)
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(copyReleaseApk)
}