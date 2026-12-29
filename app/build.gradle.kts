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
        versionCode = 6
        versionName = "4.0-beta"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        resources {
            excludes += listOf(
                "kotlin/**/*.kotlin_builtins",
                "META-INF/*.version",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1"
            )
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
