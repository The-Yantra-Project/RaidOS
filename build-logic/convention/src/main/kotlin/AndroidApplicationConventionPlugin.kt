import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** The RaidOS app module: release builds use R8 full mode with resource shrinking. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        extensions.configure<ApplicationExtension> {
            namespace = RaidOs.APPLICATION_ID
            compileSdk = RaidOs.COMPILE_SDK
            compileSdkMinor = RaidOs.COMPILE_SDK_MINOR
            defaultConfig {
                applicationId = RaidOs.APPLICATION_ID
                minSdk = RaidOs.MIN_SDK
                targetSdk = RaidOs.TARGET_SDK
                versionCode = 1
                versionName = "0.1.0"
            }
            buildFeatures.compose = true
            compileOptions {
                sourceCompatibility = RaidOs.JAVA_VERSION
                targetCompatibility = RaidOs.JAVA_VERSION
            }
            buildTypes {
                getByName("release") {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
                }
            }
        }
        configureKotlinJvmTarget()
        addComposeDependencies()
    }
}
