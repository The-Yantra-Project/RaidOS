plugins {
    id("raidos.jvm.library")
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    testImplementation(libs.kotlinx.coroutines.test)
}
