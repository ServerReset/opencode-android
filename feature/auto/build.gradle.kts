plugins {
    id("opencode.android.feature")
}

android {
    namespace = "ai.opencode.feature.auto"
}

dependencies {
    implementation(project(":feature:drive"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.car.app)
    implementation(libs.androidx.car.app.projected)
    implementation(libs.media3.session)
    implementation(libs.media3.exoplayer)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.androidx.car.app.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
}
