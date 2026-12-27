import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val keystoreB64: String? = System.getenv("KEYSTORE_BASE64")?.takeIf { it.isNotBlank() }
val localStorePath: String? = (
    System.getenv("KEYSTORE_PATH")
        ?: localProps.getProperty("karoo.keystore.path")
    )?.takeIf { it.isNotBlank() }

val storePasswordProp: String? =
    System.getenv("KEYSTORE_PASSWORD") ?: localProps.getProperty("karoo.keystore.password")
val keyAliasProp: String? =
    System.getenv("KEY_ALIAS") ?: localProps.getProperty("karoo.key.alias")
val keyPasswordProp: String? =
    System.getenv("KEY_PASSWORD") ?: localProps.getProperty("karoo.key.password")

val hasReleaseSigning = keystoreB64 != null || (localStorePath != null && File(localStorePath).exists())

val buildNum: Int = System.getenv("BUILD_NUMBER")?.toIntOrNull()
    ?: localProps.getProperty("karoo.build.number")?.toIntOrNull()
    ?: 40

val computedVersionName: String = System.getenv("RELEASE_VERSION")?.takeIf { it.isNotBlank() }
    ?: run {
        val minor = (buildNum / 10).coerceAtLeast(5)
        "2.$minor"
    }

android {
    namespace = "es.dinamicas.karoo.v2"
    compileSdk = 34

    defaultConfig {
        applicationId = "es.dinamicas.karoo.v2"
        minSdk = 26
        targetSdk = 34
        versionCode = 2010 + buildNum
        versionName = computedVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    base {
        archivesName.set("Karoo-Biomech")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                val file = if (keystoreB64 != null) {
                    File.createTempFile("dinamicas_v2", ".jks").apply {
                        writeBytes(Base64.getDecoder().decode(keystoreB64))
                    }
                } else {
                    File(localStorePath!!)
                }
                storeFile = file
                storePassword = storePasswordProp
                keyAlias = keyAliasProp
                keyPassword = keyPasswordProp
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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