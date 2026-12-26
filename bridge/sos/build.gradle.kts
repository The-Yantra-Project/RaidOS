plugins {
    id("raidos.android.compose")
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:location"))
    implementation(project(":core:designsystem"))
    implementation(project(":data:repo"))
    implementation(libs.androidx.activity.compose)
}
