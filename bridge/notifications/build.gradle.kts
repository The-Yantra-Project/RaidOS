plugins {
    id("raidos.android.library")
}

dependencies {
    implementation(project(":core:model"))
    api(libs.kotlinx.coroutines.android)
}
