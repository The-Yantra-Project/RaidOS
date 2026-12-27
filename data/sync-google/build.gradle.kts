plugins {
    id("raidos.android.library")
}

// Only the "full" APK includes this module: it carries Google Play services.
dependencies {
    implementation(project(":data:sync"))
    implementation(libs.play.services.auth)
    implementation(libs.kotlinx.coroutines.android)
}
