plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.ekod.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ekod.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 44
        versionName = "1.43"
        val buildYear = providers.environmentVariable("BUILD_YEAR")
            .orElse(
                providers.provider {
                    java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()
                }
            )
            .get()
        buildConfigField("String", "APP_VERSION_NAME", "\"${versionName}\"")
        buildConfigField("String", "BUILD_YEAR", "\"$buildYear\"")

        // Sadece Türkçe ve İngilizce dil kaynaklarını dahil et
        resourceConfigurations += listOf("tr", "en")

        // Sadece gerçek telefon işlemci mimarilerini tut (x86 emülatör dosyalarını çıkar)
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    val ks = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        if (!ks.isNullOrBlank()) {
            create("release") {
                storeFile = file(ks)
                storePassword = System.getenv("KEY_STORE_PASSWORD")
                keyAlias = System.getenv("ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        buildConfig = true
    }

    // Gereksiz lisans ve meta-data dosyalarını APK'dan temizle
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/*.kotlin_module"
        }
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
    // Modeli APK içine gömmek yerine Google Play Services üzerinden kullanır (~4 MB kazanç)
    implementation("com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1")
}
