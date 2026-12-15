plugins {
    id("opencode.android.feature")
}

android {
    namespace = "ai.opencode.feature.auto"
}

dependencies {
    implementation(project(":feature:drive"))
    implementation(project(":feature:transcript"))
    implementation(libs.androidx.activity.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
}
