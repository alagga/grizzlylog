plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.grizzlylog.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.grizzlylog.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 62
        versionName = "0.2.2-workout-preview"
    }
    val stableStore = System.getenv("GRIZZLYLOG_KEYSTORE")
    if (!stableStore.isNullOrBlank()) {
        signingConfigs.create("stablePreview") {
            storeFile = file(stableStore)
            storePassword = requireNotNull(System.getenv("GRIZZLYLOG_STORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("GRIZZLYLOG_KEY_ALIAS"))
            keyPassword = requireNotNull(System.getenv("GRIZZLYLOG_KEY_PASSWORD"))
        }
        buildTypes.getByName("debug").apply {
            signingConfig = signingConfigs.getByName("stablePreview")
            // Signed device-test previews should measure normal ART execution, not debugger overhead.
            isDebuggable = false
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":core"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
}
