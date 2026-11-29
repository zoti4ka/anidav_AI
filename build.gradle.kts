// Android app module — SCAFFOLD, NOT included in the root build (see settings.gradle).
// Requires Android SDK + matching AGP/Kotlin/Gradle. Versions must be verified; this exact
// combination could not be compiled here. See android/README.md for a remediation checklist.
//
// WHY THIS IS NOT WIRED IN (honest): on this repo (Gradle 9.8.0 + Kotlin 2.4.21 + JDK 21):
//   * AGP 8.13.2  -> needs Gradle 9.5 (Gradle removed InternalProblems in 9.6; error says use 9.5)
//   * AGP 9.0.1   -> conflicts with Kotlin-android 2.4.21 (com.android...BaseVariant removed in AGP 9)
//   * project path here contains non-ASCII -> AGP path check (android.overridePathCheck=true set,
//     but an ASCII path is recommended; consider C:\Anubad_AI)
// Recommended next: put core in a `:core` module (kotlin jvmToolchain(17), NOT applied to :android),
// match AGP+Kotlin+Gradle versions, then `include ':android'`.
plugins {
    // Choose ONE compatible combo; verify against your Gradle/JDK/Kotlin:
    // id("com.android.application") version "8.13.2"   // + Gradle 9.5 + org.jetbrains.kotlin.android
    id("com.android.application") version "9.0.1"      // AGP 9 has built-in Kotlin; match Kotlin version
    // id("org.jetbrains.kotlin.android")               // only for AGP 8.x, no version
}

android {
    namespace = "org.example.anubad"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.example.anubad"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0-SNAPSHOT"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // Recommended: implementation(project(":core")) with :core kotlin jvmToolchain(17), NOT project(":")
    // implementation(project(":core"))
}
