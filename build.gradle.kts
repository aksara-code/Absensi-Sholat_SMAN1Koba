// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // TAMBAHKAN INI:
    // Pastikan angka depan (1.9.0) sama dengan versi Kotlin di atas
    id("com.google.devtools.ksp") version "2.0.21-1.0.27" apply false
}