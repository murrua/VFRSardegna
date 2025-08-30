import java.util.Properties

plugins {
    id("com.android.application")
    alias(libs.plugins.kotlin.compose) // Add this line
    kotlin("android")
}

android {
    namespace = "com.example.vfrsardegna"
    compileSdk = 34

    kotlinOptions {
        jvmTarget = "1.8" // Or your desired Java version, matching the above
    }
    defaultConfig {
        applicationId = "com.example.vfrsardegna"
        minSdk = 30         // Wear OS 3+
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        // Leggi le chiavi da local.properties
        val props = Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) load(f.inputStream())
        }
        val mapsKey = props.getProperty("MAPS_API_KEY") ?: ""
        val openaipKey = props.getProperty("OPENAIP_API_KEY") ?: ""

        // Passa la key di Maps al Manifest
        manifestPlaceholders["MAPS_API_KEY"] = mapsKey

        // Espone la key OpenAIP a runtime
        buildConfigField("String", "OPENAIP_API_KEY", "\"$openaipKey\"") // Add quotes here    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.12"
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/AL2.0", "META-INF/LGPL2.1"
        )
    }
}

dependencies {
    // Wear Compose
    implementation("androidx.wear.compose:compose-material:1.3.1")
    implementation("androidx.wear.compose:compose-foundation:1.3.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(libs.watchface.complications.data.source.ktx)
    implementation("androidx.wear.protolayout:protolayout:1.2.0") // Or the latest version
    implementation("androidx.wear.protolayout:protolayout-material:1.2.0") // For protolayout material components
    implementation(libs.tiles)
    implementation(libs.tiles.material)
    implementation(libs.tiles.tooling.preview) // Add this line

    // For Tile previews in Android Studio (optional, but recommended)
    implementation(libs.horologist.tiles)
    // implementation(libs.core.splashscreen) // Removed
    implementation("androidx.core:core-ktx:1.13.1")

    // Google Play Services: Maps + Location
    implementation("com.google.android.gms:play-services-maps:18.2.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")

    // Maps Utils (SphericalUtil, ecc.)
    implementation("com.google.maps.android:android-maps-utils:3.8.2")

    // Kotlin coroutines (opzionale, utile se espandi)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Base Wear compat (UI, gestures) – opzionale
    implementation("androidx.wear:wear:1.3.0")
}
}
