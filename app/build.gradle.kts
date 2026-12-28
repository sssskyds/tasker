import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.tasktracker.nvpdtx"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "2.4.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("debugConfig") {
            val ksFile = file("${rootDir}/debug.keystore")
            val ksBase64 = file("${rootDir}/debug.keystore.base64")
            if (!ksFile.exists() && ksBase64.exists()) {
                ksFile.writeBytes(Base64.getMimeDecoder().decode(ksBase64.readText()))
            }
            storeFile = ksFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    // Your own release key. Set these in ~/.gradle/gradle.properties or as environment variables,
    // never in this repository.
    fun releaseSecret(name: String): String? =
        (findProperty(name) as String?) ?: System.getenv(name)
    val releaseStoreFile = releaseSecret("RELEASE_STORE_FILE")
    if (releaseStoreFile != null) {
        signingConfigs.create("release") {
            storeFile = file(releaseStoreFile)
            storePassword = releaseSecret("RELEASE_STORE_PASSWORD")
            keyAlias = releaseSecret("RELEASE_KEY_ALIAS")
            keyPassword = releaseSecret("RELEASE_KEY_PASSWORD")
        }
    }
    // Without a debug.keystore in the project, fall back to the one Android Studio creates
    val debugSigning = signingConfigs.getByName("debugConfig").takeIf { it.storeFile?.exists() == true }
        ?: signingConfigs.getByName("debug")

    buildTypes {
        debug {
            signingConfig = debugSigning
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: debugSigning
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.okhttp)
    implementation(libs.androidx.browser)
    implementation(libs.play.services.auth)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
