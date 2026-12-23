plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.ekod.app"
    compileSdk = 35

    val envVersionCode = System.getenv("VERSION_CODE")?.toIntOrNull()
    val envVersionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() }

    defaultConfig {
        applicationId = "com.ekod.app"
        minSdk = 24
        targetSdk = 35
        versionCode = envVersionCode ?: 1
        versionName = envVersionName ?: "1.0"
    }

    val ks = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        if (!ks.isNullOrBlank()) {
            create("release") {
                storeFile = file(ks)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        encoding = "UTF-8"
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    listOf("camera2", "lifecycle", "view", "mlkit-vision").forEach {
        implementation("androidx.camera:camera-$it:1.4.1")
    }
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
}