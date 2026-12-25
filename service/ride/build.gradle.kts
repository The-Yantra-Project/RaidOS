plugins {
    id("raidos.android.library")
}

dependencies {
    implementation(project(":bike:link"))
    implementation(project(":bike:protocol"))
    implementation(project(":bridge:notifications"))
    implementation(project(":bridge:dnd"))
    implementation(project(":core:location"))
    implementation(project(":core:map"))
    implementation(project(":nav:notify"))
    implementation(project(":domain:trip"))
    implementation(project(":data:repo"))
    implementation(libs.androidx.lifecycle.service)
}
