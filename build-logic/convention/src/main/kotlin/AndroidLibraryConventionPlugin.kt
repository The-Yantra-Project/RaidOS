import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Android library with the shared SDK levels and a namespace taken from the module path. */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        extensions.configure<LibraryExtension> {
            namespace = raidOsNamespace()
            compileSdk = RaidOs.COMPILE_SDK
            compileSdkMinor = RaidOs.COMPILE_SDK_MINOR
            defaultConfig {
                minSdk = RaidOs.MIN_SDK
            }
            compileOptions {
                sourceCompatibility = RaidOs.JAVA_VERSION
                targetCompatibility = RaidOs.JAVA_VERSION
            }
        }
        configureKotlinJvmTarget()
        dependencies {
            add("testImplementation", libs.lib("kotlin-test-junit"))
        }
    }
}
