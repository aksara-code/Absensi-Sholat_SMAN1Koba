plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.example.absensisholatsman1koba"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.example.absensisholatsman1koba"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    val room_version = "2.6.1"
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)

    // BAGIAN INI YANG MENGGUNAKAN KSP:
    // Gunakan "ksp" bukannya "kapt" atau "annotationProcessor"
    ksp(libs.androidx.room.compiler)
    // CameraX
    val cameraVersion = "1.3.1"
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // ML Kit Barcode Scanning (Offline)
    implementation(libs.barcode.scanning)

    // Permission handling (Opsional tapi disarankan untuk Compose)
    implementation(libs.accompanist.permissions)

    val lifecycle_version = "2.6.2" // Atau versi terbaru

    // 1. UNTUK ERROR viewModel() dan viewModelScope
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)

    // 2. UNTUK ERROR LocalLifecycleOwner
    implementation(libs.androidx.lifecycle.runtime.compose)

    // 3. UNTUK ERROR Icons (QrCodeScanner & Close)
    // Icon standar hanya sedikit, untuk scan QR butuh yang "extended"
    implementation(libs.androidx.compose.material.icons.extended)

    // 1. Perbaikan error: viewModel() dan viewModelScope
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycle_version")

    // 2. Perbaikan error: LocalLifecycleOwner
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycle_version")

    // 3. Perbaikan error: Icons (QrCodeScanner, Close, CheckCircle)
    // Ikon standar sangat terbatas, kita butuh yang "Extended"
    implementation("androidx.compose.material:material-icons-extended:1.6.8")
}