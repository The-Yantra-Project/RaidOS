plugins {
    id("raidos.android.compose")
}

dependencies {
    api(project(":core:map"))
    api(project(":bridge:notifications"))
    implementation(project(":nav:osm"))
}
