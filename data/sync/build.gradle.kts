plugins {
    id("raidos.android.library")
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.serialization.json)
}
