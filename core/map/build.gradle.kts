plugins {
    id("raidos.android.compose")
}

dependencies {
    api(project(":core:model"))
    api(libs.kotlinx.coroutines.core)
}
