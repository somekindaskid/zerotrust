plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val signingValues = listOf("ZT_SIGNING_STORE_FILE","ZT_SIGNING_STORE_PASSWORD","ZT_SIGNING_KEY_ALIAS","ZT_SIGNING_KEY_PASSWORD").map { System.getenv(it) }
val persistentSigning = signingValues.all { !it.isNullOrBlank() }
require(persistentSigning || signingValues.all { it.isNullOrBlank() }) { "Supply all four signing settings or none" }

android {
    if (persistentSigning) {
        signingConfigs.create("persistentDev") {
            storeFile = file(requireNotNull(signingValues[0]))
            storePassword = signingValues[1]
            keyAlias = signingValues[2]
            keyPassword = signingValues[3]
        }
    }
    namespace = "life.zerotrust.dev"
    compileSdk = 35
    defaultConfig {
        applicationId = "life.zerotrust.dev"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("ZT_VERSION_CODE")?.toInt() ?: 1
        versionName = "0.1.0-dev"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            if (persistentSigning) signingConfig = signingConfigs.getByName("persistentDev")
        }
    }
}

// Run the platform-independent crypto tests on the JVM in CI.
android.sourceSets.getByName("test").java.srcDir("../tests")
dependencies {
    testImplementation("junit:junit:4.13.2")
}
