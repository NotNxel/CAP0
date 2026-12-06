import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Optional build-time Gemini key (GitHub secret GEMINI_API_KEY or local.properties).
// The key can also be pasted in-app (OUTSMART > settings) at runtime.
val geminiKey: String = (System.getenv("GEMINI_API_KEY") ?: localProps.getProperty("GEMINI_API_KEY") ?: "")
    .replace("\"", "")

// Stable signing so every release installs as an update over the previous one.
// Override with your own keystore through env vars (CAP0_KEYSTORE_*) in CI.
val ksPath: String = System.getenv("CAP0_KEYSTORE_PATH") ?: rootProject.file("keystore/cap0-ci.jks").path
val ksPass: String = System.getenv("CAP0_KEYSTORE_PASSWORD") ?: "cap0studio"
val ksAlias: String = System.getenv("CAP0_KEY_ALIAS") ?: "cap0"
val ksKeyPass: String = System.getenv("CAP0_KEY_PASSWORD") ?: "cap0studio"

android {
    namespace = "com.cap0.studio"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.cap0.studio"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.2.0"

        ndk {
            // arm64 for phones, x86_64 for the CI emulator smoke test.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiKey\"")
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        create("cap0") {
            storeFile = file(ksPath)
            storePassword = ksPass
            keyAlias = ksAlias
            keyPassword = ksKeyPass
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("cap0")
        }
        debug {
            signingConfig = signingConfigs.getByName("cap0")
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

    androidResources {
        noCompress += listOf("glb")
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES",
                "/META-INF/io.netty.versions.properties",
                "/META-INF/*.kotlin_module",
            )
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
        )
    }
}

ksp {
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.filament.android)
    implementation(libs.filament.gltfio)

    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)

    implementation(libs.mlkit.subject.segmentation)
    implementation(libs.mlkit.face)
    implementation(libs.play.services.base)

    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.gemini.generativeai)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.exifinterface)
    implementation(libs.coil.compose)
    implementation(libs.haze)
}
