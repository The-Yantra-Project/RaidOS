plugins {
    id("raidos.android.feature")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":domain:trip"))
    implementation(project(":bridge:sos"))
    implementation(project(":bridge:dnd"))
    implementation(project(":bike:link"))
    implementation(project(":core:location"))
    implementation(project(":domain:garage"))
    implementation(libs.androidx.activity.compose)
}
