plugins {
    id("raidos.android.compose")
}

// Only the "full" APK includes this module: it carries Google's non-free Navigation SDK.
dependencies {
    implementation(project(":core:map"))
    implementation(libs.google.navigation)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
