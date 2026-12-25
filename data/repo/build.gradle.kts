plugins {
    id("raidos.android.library")
}

dependencies {
    api(project(":core:model"))
    implementation(project(":data:db"))
    implementation(project(":data:telemetry"))
    implementation(project(":data:sync"))
    api(libs.kotlinx.coroutines.core)
}
