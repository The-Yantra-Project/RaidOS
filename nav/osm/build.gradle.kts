plugins {
    id("raidos.android.compose")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":core:location"))
    implementation(project(":core:designsystem"))
    implementation(libs.maplibre.android)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
