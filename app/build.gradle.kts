plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.irfan.addetektif"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.irfan.addetektif"
        minSdk = 26
        targetSdk = 34
        versionCode = (project.findProperty("appCode") as String?)?.toIntOrNull() ?: 10
        versionName = (project.findProperty("appVersion") as String?) ?: "0.8.1"
    }

    // Keystore tetap di repo (ci/) supaya tanda tangan APK stabil antar rilis -> update bisa menimpa.
    signingConfigs {
        create("ci") {
            storeFile = file("../ci/ci.keystore")
            storePassword = "addetektif"
            keyAlias = "addetektif"
            keyPassword = "addetektif"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("ci")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
}
