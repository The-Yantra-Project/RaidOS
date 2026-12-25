plugins {
    id("raidos.android.feature")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":bike:link"))
    implementation(project(":bridge:notifications"))
    implementation(libs.androidx.activity.compose)
}
