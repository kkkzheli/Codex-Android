// © 2026 kkkzheli — Codex for Android (kkkzheli)
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Release signing material lives outside the repository (D:\ClaudeCode\Codex-Android-keys by
// default). Never commit keystore.properties or the keystore itself.
val keystorePropertiesFile = listOf(
    rootProject.file("keystore.properties"),
    rootProject.file("../Codex-Android-keys/keystore.properties"),
).firstOrNull { it.isFile }
val keystoreProperties = Properties().apply {
    keystorePropertiesFile?.inputStream()?.use { load(it) }
}
val hasReleaseKeystore = keystoreProperties.getProperty("storeFile")?.let { file(it).isFile } == true

android {
    namespace = "com.kkkzheli.codexandroid"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kkkzheli.codexandroid"
        minSdk = 29
        targetSdk = 28
        versionCode = 10
        versionName = "0.2.8"

        buildConfigField("String", "APP_AUTHOR", "\"kkkzheli\"")
        buildConfigField("String", "EXPECTED_CERT_SHA256", "\"\"")
        buildConfigField("long", "BUILD_TIME_MS", "${System.currentTimeMillis()}L")

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            buildConfigField("String", "EXPECTED_CERT_SHA256", "\"${keystoreProperties.getProperty("certSha256").orEmpty()}\"")
        }
        debug {
            isMinifyEnabled = false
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
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    androidResources {
        noCompress += listOf("gz", "tgz")
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

val runtimeAssetPaths = listOf(
    "src/main/assets/runtime/debian-rootfs.tgz",
    "src/main/assets/runtime/codex-0.180.0-linux-arm64.tgz",
    "src/main/assets/runtime/runtime.json",
    "src/main/assets/runtime/cacert.pem",
    "src/main/jniLibs/arm64-v8a/libproot.so",
    "src/main/jniLibs/arm64-v8a/libproot_loader.so",
    "src/main/jniLibs/arm64-v8a/libtalloc_impl.so",
    "src/main/jniLibs/arm64-v8a/libandroid_shmem.so",
)

tasks.register("checkRuntimeAssets") {
    doLast {
        val missing = runtimeAssetPaths.filter {
            val file = file(it)
            !file.isFile || file.length() == 0L
        }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Missing runtime assets: $missing. Run: python scripts/fetch_runtime.py",
            )
        }
    }
}

tasks.named("preBuild") {
    dependsOn("checkRuntimeAssets")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.runtime:runtime")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
