plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "systems.victis.plantcare"
    compileSdk = 35

    defaultConfig {
        applicationId = "systems.victis.plantcare"
        // Android 8: java.time and notification channels without extra libraries.
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Reproducible builds for F-Droid: no build time or dependency blob baked into the APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // Framework only: no AndroidX, no Google libraries, nothing downloaded at run time.
    // The unit tests need a real org.json (Android's copy only exists on a phone). Not shipped in the app.
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
