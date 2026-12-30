import java.io.File

plugins {
    id("com.android.application")
}

android {
    namespace = "com.reminduntildone"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.reminduntildone"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "1.3.0"
    }

    signingConfigs {
        val ksPath = System.getenv("RELEASE_KEYSTORE")
        if (!ksPath.isNullOrBlank() && File(ksPath).exists()) {
            create("release") {
                storeFile = File(ksPath)
                storePassword = System.getenv("RELEASE_STORE_PASS") ?: ""
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "reminduntildone"
                keyPassword = System.getenv("RELEASE_KEY_PASS") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    // Pure Android framework SDK — zero third-party or network dependencies
}
