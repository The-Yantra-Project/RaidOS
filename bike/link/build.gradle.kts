plugins {
    id("raidos.android.library")
}

dependencies {
    api(project(":bike:protocol"))
    api(libs.kotlinx.coroutines.android)
}
