plugins {
    id("raidos.android.compose")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":nav:osm"))
    implementation(project(":bridge:notifications"))
}
