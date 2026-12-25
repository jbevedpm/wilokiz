plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The signing key stays outside the source. Without it, the release build comes out unsigned.
val keystorePath: String? = System.getenv("WILOKIZ_KEYSTORE")

android {
    // Neutral on purpose: the app can change its name without becoming a different app.
    namespace = "app.mascota.widget"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.mascota.widget"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "0.3.1"
    }
    signingConfigs {
        if (keystorePath != null) create("own") {
            storeFile = file(keystorePath)
            storePassword = "android"
            keyAlias = "mascota"
            keyPassword = "android"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("own")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isIncludeAndroidResources = true; unitTests.all { it.maxParallelForks = 2 } }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
