plugins {
    id("com.android.test")
    id("org.jetbrains.kotlin.android")
    id("androidx.baselineprofile")
}

import com.android.build.api.dsl.ManagedVirtualDevice

android {
    namespace = "com.vocablearn.baselineprofile"
    compileSdk = 35

    defaultConfig {
        minSdk = 28
        // ColorOS blocks shell `pm grant` (no GRANT_RUNTIME_PERMISSIONS), which breaks the
        // BaselineProfileRule's GrantPermissionRule. Targeting SDK 32 keeps
        // READ/WRITE_EXTERNAL_STORAGE install-time permissions, so they are already granted
        // and the rule skips the failing grant.
        targetSdk = 32
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // Generates profiles for the app module.
    targetProjectPath = ":app"

    testOptions {
        managedDevices {
            devices {
                create<ManagedVirtualDevice>("pixel2Api30") {
                    device = "Pixel 2"
                    apiLevel = 30
                    systemImageSource = "aosp"
                }
            }
        }
    }
}

// Run on a Gradle-managed emulator: the connected OnePlus phone blocks the profile flow
// (ColorOS denies shell `pm grant` and `/data/misc/profiles` access).
baselineProfile {
    useConnectedDevices = false
    managedDevices += "pixel2Api30"
}

dependencies {
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test.espresso:espresso-core:3.5.0")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.3.3")
}
