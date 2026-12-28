plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dz.morshid.tawjih"
    compileSdk = 35
    defaultConfig {
        applicationId = "dz.morshid.tawjih"
        minSdk = 23
        targetSdk = 35
        versionCode = 11
        versionName = "0.11.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("MORSHID_KEYSTORE_FILE")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("MORSHID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MORSHID_KEY_ALIAS") ?: "morshid"
                keyPassword = System.getenv("MORSHID_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    // Apache POI Android port: supports legacy XLS and modern XLSX workbooks.
    implementation("com.github.SUPERCILEX.poi-android:poi:3.17")
    implementation("com.github.SUPERCILEX.poi-android:proguard:3.17")
    compileOnly("org.apache.poi:poi-ooxml:3.17")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("org.opencv:opencv:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
