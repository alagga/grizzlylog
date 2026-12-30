import java.security.MessageDigest

plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Hash only the parser, projection, identity and statistics inputs, not
// versionCode, styling, or unrelated screens. Schema changes are included.
val projectionCore=setOf("ProjectionCodec","PlanParser","GridDiscovery","LegacyPlanReader","ImportMeasurements",
    "ImportReview","ImportPolicy","ExerciseIdentity","PlanSelection","Training","RepNotation","CompletionMarkers",
    "NoteDistribution","TrainingStatistics","StatsBlockTimeline","WorkoutChecklist","ExerciseHistoryScope",
    "TrainingCalendar","WorkoutTiming","ExerciseLinks","PreviousExercise")
val projectionApp=setOf("ProjectionCache","PlanCache","PlanProjection","StatisticsProjection","LocalTraining")
val projectionFiles=(rootProject.fileTree("core/src/main/kotlin") { include("**/*.kt") }.files.filter { it.nameWithoutExtension in projectionCore }+
    fileTree("src/main/kotlin") { include("**/*.kt") }.files.filter { it.nameWithoutExtension in projectionApp }).sortedBy { it.name }
val projectionRevision=MessageDigest.getInstance("SHA-256").apply {
    projectionFiles.forEach { update(it.name.toByteArray());update(0.toByte());update(it.readBytes());update(0.toByte()) }
}.digest().joinToString("") { "%02x".format(it.toInt() and 255) }

android {
    namespace = "com.grizzlylog.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.grizzlylog.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 101
        buildConfigField("String","PROJECTION_REVISION","\"$projectionRevision\"")
        versionName = "0.3.0-beta.2"
    }
    val stableStore = System.getenv("GRIZZLYLOG_KEYSTORE")
    if (!stableStore.isNullOrBlank()) {
        signingConfigs.create("stablePreview") {
            storeFile = file(stableStore)
            storePassword = requireNotNull(System.getenv("GRIZZLYLOG_STORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("GRIZZLYLOG_KEY_ALIAS"))
            keyPassword = requireNotNull(System.getenv("GRIZZLYLOG_KEY_PASSWORD"))
        }
        buildTypes.getByName("release").apply {
            signingConfig = signingConfigs.getByName("stablePreview")
            isDebuggable = false
        }
        buildTypes.getByName("debug").apply {
            signingConfig = signingConfigs.getByName("stablePreview")
            // Signed device-test previews should measure normal ART execution, not debugger overhead.
            isDebuggable = false
        }
    }
    buildFeatures { compose = true; buildConfig = true }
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
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
}
