plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

val stableVersion = providers.gradleProperty("workoutVersionName").get()
val stableComponent = "(0|[1-9][0-9]*)"
require(stableVersion.matches(Regex("$stableComponent\\.$stableComponent\\.$stableComponent"))) {
    "workoutVersionName must be a stable MAJOR.MINOR.PATCH"
}
val buildCode = providers.gradleProperty("workoutVersionCode").get().toIntOrNull()
    ?: error("workoutVersionCode must be an integer")
require(buildCode in 2..2_100_000_000) { "workoutVersionCode outside supported range" }

android {
    namespace = "dev.saviola.personalworkout"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.saviola.personalworkout"
        minSdk = 26
        targetSdk = 36
        versionCode = buildCode
        versionName = stableVersion
    }
    buildTypes.getByName("debug").versionNameSuffix = "-dev"
    buildFeatures { compose = true }
    testOptions.unitTests.isIncludeAndroidResources = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":core:designsystem"))
    implementation(libs.appcompat)
    implementation(libs.lifecycle.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.robolectric)
}
