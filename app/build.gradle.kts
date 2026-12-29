plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.perezsystems.klarityhd"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.perezsystems.klarityhd"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "1.0.7"
    }

    // Llave propia y fija de Perez Systems (secreto de GitHub Actions).
    // Antes se firmaba con la llave debug de cada servidor y Android
    // rechazaba actualizar por firma distinta.
    signingConfigs {
        create("release") {
            storeFile = file("klarityhd-release.p12")
            storeType = "PKCS12"
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
            keyAlias = "klarityhd"
            keyPassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
}
