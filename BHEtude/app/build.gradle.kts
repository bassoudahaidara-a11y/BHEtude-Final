plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.bassouda.etude"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.bassouda.etude"
        minSdk = 30
        targetSdk = 35
        versionCode = 10
        versionName = "9.0"
    }
    // Clé de signature fixe : chaque nouvelle version s'installe PAR-DESSUS l'ancienne sans effacer tes leçons.
    signingConfigs {
        create("bh") {
            storeFile = file("bh.keystore")
            storePassword = "bhetude2026"
            keyAlias = "bh"
            keyPassword = "bhetude2026"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("bh") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("bh")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
dependencies {
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.android.gms:play-services-tasks:18.2.0")
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
}
