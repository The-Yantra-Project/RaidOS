plugins {
    id("raidos.android.library")
}

android {
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    api(project(":core:model"))
    implementation(project(":data:db"))
    implementation(project(":data:telemetry"))
    implementation(project(":data:sync"))
    implementation(project(":domain:trip"))
    api(project(":domain:garage"))
    implementation(libs.androidx.work.runtime)
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
