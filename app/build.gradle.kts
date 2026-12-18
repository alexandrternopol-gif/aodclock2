plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.alex.aodclock"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.alex.aodclock2"
        minSdk = 27
        targetSdk = 36
        versionCode = 18
        versionName = "4.7-Rig"
    }

    // Один и тот же ключ для всех сборок, чтобы обновления ставились поверх
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
