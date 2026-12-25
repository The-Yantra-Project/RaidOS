plugins {
    id("raidos.android.library")
}

dependencies {
    api(project(":core:model"))
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
}
