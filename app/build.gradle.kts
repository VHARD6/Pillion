plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.custom.athercompanion"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.custom.athercompanion"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "2.1-lite"
    }

    buildTypes {
        release {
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // Zero heavy UI/AndroidX libraries for minimal APK size, RAM, and CPU on 3GB devices
    testImplementation("junit:junit:4.13.2")
}
