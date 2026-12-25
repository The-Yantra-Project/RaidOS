plugins {
    id("raidos.android.feature")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":domain:trip"))
    implementation(project(":bridge:sos"))
}
