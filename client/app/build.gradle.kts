plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "life.zerotrust.dev"
    compileSdk = 35
    defaultConfig {
        applicationId = "life.zerotrust.dev"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-dev"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
    }
}

// Run the platform-independent crypto tests on the JVM in CI.
android.sourceSets.getByName("test").java.srcDir("../tests")
dependencies {
    testImplementation("junit:junit:4.13.2")
}
