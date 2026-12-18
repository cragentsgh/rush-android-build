plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing comes from CI secrets (RUSH_KEYSTORE is a path to the decoded PKCS12 file).
val ks = System.getenv("RUSH_KEYSTORE")

android {
    namespace = "in.algofunds.colorrush"
    compileSdk = 35
    defaultConfig {
        applicationId = "in.algofunds.colorrush"
        minSdk = 24
        targetSdk = 35
        versionCode = (System.getenv("BUILD_NO") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "1.0"
    }
    signingConfigs {
        if (ks != null) create("release") {
            storeFile = file(ks)
            storeType = "pkcs12"
            storePassword = System.getenv("RUSH_KEYSTORE_PASSWORD")
            keyAlias = "colorrush"
            keyPassword = System.getenv("RUSH_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (ks != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.webkit:webkit:1.12.1")
}
