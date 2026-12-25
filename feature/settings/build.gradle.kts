plugins {
    id("raidos.android.feature")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":bike:link"))
    implementation(libs.androidx.activity.compose)
}
