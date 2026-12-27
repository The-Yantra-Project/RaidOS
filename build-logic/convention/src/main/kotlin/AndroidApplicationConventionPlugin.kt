import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * The RaidOS app module.
 *
 * Version name and code come from the latest `vX.Y.Z` git tag; release builds use R8 full
 * mode with resource shrinking.
 */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        val version = gitVersion()
        extensions.configure<ApplicationExtension> {
            namespace = RaidOs.APPLICATION_ID
            compileSdk = RaidOs.COMPILE_SDK
            compileSdkMinor = RaidOs.COMPILE_SDK_MINOR
            defaultConfig {
                applicationId = RaidOs.APPLICATION_ID
                minSdk = RaidOs.MIN_SDK
                targetSdk = RaidOs.TARGET_SDK
                versionCode = version.code
                versionName = version.name
            }
            buildFeatures.compose = true
            compileOptions {
                sourceCompatibility = RaidOs.JAVA_VERSION
                targetCompatibility = RaidOs.JAVA_VERSION
                // The Google Navigation SDK needs java.time and NIO on every module that sees it.
                isCoreLibraryDesugaringEnabled = true
            }
            buildTypes {
                getByName("debug") {
                    versionNameSuffix = "-debug"
                }
                getByName("release") {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
                }
                // Release code, debug-signed and profileable, for the :benchmark module to measure.
                create("benchmark") {
                    initWith(getByName("release"))
                    signingConfig = signingConfigs.getByName("debug")
                    matchingFallbacks += "release"
                }
            }
        }
        configureKotlinJvmTarget()
        addComposeDependencies()
        dependencies { add("coreLibraryDesugaring", libs.lib("desugar-jdk-libs-nio")) }
    }
}
