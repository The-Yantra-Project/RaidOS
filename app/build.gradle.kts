import java.util.Properties

plugins {
    id("raidos.android.application")
}

val localProperties = Properties().also { p ->
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { p.load(it) }
}

/** A signing value from the environment (CI) or local.properties (desk); null when unset. */
fun secret(name: String): String? = System.getenv(name) ?: localProperties.getProperty(name)

android {
    defaultConfig {
        manifestPlaceholders["MAPS_API_KEY"] = localProperties.getProperty("MAPS_API_KEY", "")
    }

    // Signing is optional, so anyone can build an unsigned release from the source.
    val keystore = secret("RAIDOS_KEYSTORE")?.let(rootProject::file)?.takeIf { it.exists() }
    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = keystore
            storePassword = secret("RAIDOS_KEYSTORE_PASSWORD")
            keyAlias = secret("RAIDOS_KEY_ALIAS")
            keyPassword = secret("RAIDOS_KEY_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    // full: Google in-app navigation and Drive sync, which use Google's non-free SDKs.
    // free: only free software; OSM navigation and the Google Maps app's turn feed.
    flavorDimensions += "distribution"
    productFlavors {
        create("full") { dimension = "distribution" }
        create("free") {
            dimension = "distribution"
            versionNameSuffix = "-free"
        }
    }

    // Compressed native code: a GitHub download is about half the size, at the cost of a larger install.
    packaging.jniLibs.useLegacyPackaging = true

    // One APK per phone chip; the map engines are native code.
    splits.abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a")
        isUniversalApk = false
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
    "fullImplementation"(project(":nav:google"))
    "fullImplementation"(project(":data:sync-google"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
}
