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

// `-Dcar.golden.record=true` re-records the car UI goldens (see CarHomeGoldenTest).
tasks.withType<Test>().configureEach {
    systemProperty("car.golden.record", System.getProperty("car.golden.record", "false"))
}
