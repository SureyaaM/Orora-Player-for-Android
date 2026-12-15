import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.orora.player"
    // Round-15F (Google Play release channel): compileSdk/targetSdk 36 (Android 16).
    // Requires AGP >= 8.9.1 + Gradle >= 8.11.1 (wrapper updated accordingly).
    compileSdk = 36

    defaultConfig {
        applicationId = "com.orora.player"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0"
        vectorDrawables { useSupportLibrary = true }
    }

    // Play release signing (round-15+): the upload keystore lives OUTSIDE the repo
    // (~/.secrets/orora-upload-keystore.p12, password in a 600-perm file) so no secret
    // is ever committed. If the keystore is absent the release build stays unsigned.
    val uploadKs = File(System.getProperty("user.home"), ".secrets/orora-upload-keystore.p12")
    val uploadKsPassFile = File(System.getProperty("user.home"), ".secrets/orora-upload-keystore.txt")
    val uploadKsReady = uploadKs.exists() && uploadKsPassFile.exists()
    if (uploadKsReady) {
        signingConfigs {
            create("release") {
                storeFile = uploadKs
                storePassword = uploadKsPassFile.readText().trim()
                keyAlias = "orora-upload"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
        }
        release {
            isMinifyEnabled = false
            signingConfig = if (uploadKsReady) signingConfigs.getByName("release") else null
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
        // Round-15 (S3): AGP 8 does not generate BuildConfig unless asked,
        // every Log.x in the app is gated behind BuildConfig.DEBUG, so release
        // builds must still have the class (emitting nothing at runtime).
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.10"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
