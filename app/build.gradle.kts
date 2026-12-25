plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.okta.lut"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.okta.lut"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        val repo = System.getenv("GITHUB_REPOSITORY") ?: "oktaa748/OktaLUT"
        buildConfigField("String", "REPO", "\"$repo\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
}
