import com.android.build.api.dsl.DynamicFeatureExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** An on-demand feature module, delivered through Play Feature Delivery. */
class AndroidDynamicFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.dynamic-feature")
        extensions.configure<DynamicFeatureExtension> {
            namespace = raidOsNamespace()
            compileSdk = RaidOs.COMPILE_SDK
            compileSdkMinor = RaidOs.COMPILE_SDK_MINOR
            defaultConfig {
                minSdk = RaidOs.MIN_SDK
            }
            compileOptions {
                sourceCompatibility = RaidOs.JAVA_VERSION
                targetCompatibility = RaidOs.JAVA_VERSION
                // The Google Navigation SDK needs java.time and NIO on every module that sees it.
                isCoreLibraryDesugaringEnabled = true
            }
        }
        configureKotlinJvmTarget()
        dependencies {
            add("implementation", project(":app"))
            add("coreLibraryDesugaring", libs.lib("desugar-jdk-libs-nio"))
        }
    }
}
