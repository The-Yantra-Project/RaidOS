plugins {
    id("raidos.android.library")
}

dependencies {
    implementation(project(":bridge:sos"))
    implementation(project(":data:repo"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
