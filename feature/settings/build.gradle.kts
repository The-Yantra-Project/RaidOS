plugins {
    id("raidos.android.feature")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":bike:link"))
    implementation(project(":bridge:notifications"))
    implementation(project(":bridge:dnd"))
    implementation(project(":bridge:sos"))
    implementation(libs.androidx.activity.compose)
}
