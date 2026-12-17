plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Support details come from private GitHub secrets at build time, so they are
// never written in this public code. Blank when building on your own PC.
fun secret(name: String): String =
    (System.getenv(name) ?: "").trim().replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "au.cardprice.scanner"
    compileSdk = 35

    defaultConfig {
        applicationId = "au.cardprice.scanner"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.7"

        buildConfigField("String", "SUPPORT_PAYPAL", "\"${secret("SUPPORT_PAYPAL")}\"")
        buildConfigField("String", "SUPPORT_BANK_NAME", "\"${secret("SUPPORT_BANK_NAME")}\"")
        buildConfigField("String", "SUPPORT_BSB", "\"${secret("SUPPORT_BSB")}\"")
        buildConfigField("String", "SUPPORT_ACCOUNT", "\"${secret("SUPPORT_ACCOUNT")}\"")
        buildConfigField("String", "SUPPORT_PAYID", "\"${secret("SUPPORT_PAYID")}\"")
    }

    // One permanent signing key, so each new APK installs over the old one (keeps your card list).
    // GitHub writes it from the private SIGNING_KEY_B64 secret before building.
    val sharedKey = file("cardprice-signing.keystore")
    signingConfigs {
        create("shared") {
            storeFile = sharedKey
            storePassword = System.getenv("SIGNING_PASSWORD") ?: ""
            keyAlias = "cardprice"
            keyPassword = System.getenv("SIGNING_PASSWORD") ?: ""
        }
    }

    buildTypes {
        debug {
            if (sharedKey.exists()) signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Camera
    val camerax = "1.4.1"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    // On-device text reading (reads the set code, e.g. MACR-EN036)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Card image loading with disk cache
    implementation("io.coil-kt:coil-compose:2.7.0")
}
