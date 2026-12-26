import java.util.Properties

plugins {
    id("raidos.android.application")
}

val localProperties = Properties().also { p ->
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { p.load(it) }
}

android {
    dynamicFeatures += setOf(":nav:google")
    defaultConfig {
        manifestPlaceholders["MAPS_API_KEY"] = localProperties.getProperty("MAPS_API_KEY", "")
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":data:repo"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:map"))
    implementation(project(":nav:osm"))
    implementation(project(":nav:notify"))
    implementation(project(":service:ride"))
    implementation(project(":bridge:actions"))
    implementation(project(":bridge:dnd"))
    implementation(project(":bridge:sos"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:ride"))
    implementation(project(":feature:history"))
    implementation(project(":feature:garage"))
    implementation(project(":feature:parking"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.play.feature.delivery)
}
