plugins {
    id("raidos.android.dynamic.feature")
    id("org.jetbrains.kotlin.plugin.compose")
}

dependencies {
    implementation(project(":core:map"))
    implementation(libs.google.navigation)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
