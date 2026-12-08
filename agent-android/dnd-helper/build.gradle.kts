plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.mdmesh.dndhelper"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.mdmesh.dndhelper"
        minSdk = 24
        targetSdk = 34
        versionCode = 7
        versionName = "1.0.6"
    }
    signingConfigs {
        create("release") {
            System.getenv("MDM_RELEASE_STORE_FILE")?.let { storeFile = file(it) }
            storePassword = System.getenv("MDM_RELEASE_STORE_PASSWORD")
            keyAlias = System.getenv("MDM_RELEASE_KEY_ALIAS")
            keyPassword = System.getenv("MDM_RELEASE_KEY_PASSWORD")
        }
    }
    buildTypes {
        getByName("release") {
            if (System.getenv("MDM_RELEASE_STORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation(libs.junit)
}
