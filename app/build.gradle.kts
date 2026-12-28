import com.android.build.gradle.internal.api.BaseVariantOutputImpl

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.btbattery.alert"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.btbattery.alert"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    applicationVariants.all {
        val variantVersion = versionName
        outputs.all {
            (this as BaseVariantOutputImpl).outputFileName = "BTBatteryAlert-v$variantVersion.apk"
        }
    }
}

dependencies {
    // Zero-bloat: pure Android framework + Kotlin stdlib only.
}
