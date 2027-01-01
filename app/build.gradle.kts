plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.local.brook"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.local.brook"
        minSdk = 29
        targetSdk = 35
        versionCode = 3
        versionName = "0.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    androidResources {
        noCompress += listOf("ort", "onnx", "txt")
    }

    buildTypes {
        release {
            // Keep bytecode & XML un-minified so Android 14/15 AccessibilityService
            // metadata and Sherpa-ONNX JNI bridges are never stripped by R8.
            isMinifyEnabled = false
            isShrinkResources = false
            // Sign with debug key in CI if no custom release keystore is provided,
            // so the APK is immediately installable on any Android device.
            signingConfig = signingConfigs.getByName("debug")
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
        viewBinding = true
    }
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    testImplementation("junit:junit:4.13.2")
}
