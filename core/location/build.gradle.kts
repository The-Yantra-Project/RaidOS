plugins {
    id("raidos.android.library")
}

dependencies {
    api(project(":core:model"))
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.android)
}
