plugins {
    id("raidos.android.library")
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:location"))
    implementation(project(":data:repo"))
}
