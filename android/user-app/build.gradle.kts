// 项目根目录的 build.gradle.kts

plugins {
    // 🔴 只声明插件，不应用
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
}

allprojects {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") } // 用于 MPAndroidChart
    }
}