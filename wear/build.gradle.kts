plugins {
    id("opencode.android.application")
}

android {
    namespace = "ai.opencode.wear"
    defaultConfig {
        applicationId = "ai.opencode.drive.wear"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(project(":feature:drive"))
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)
    implementation(libs.androidx.activity.compose)
    debugImplementation(libs.wear.compose.ui.tooling)
}
