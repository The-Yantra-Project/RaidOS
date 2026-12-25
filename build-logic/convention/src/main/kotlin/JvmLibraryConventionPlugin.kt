import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Pure Kotlin/JVM module: no Android APIs, unit tests with kotlin-test. */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = RaidOs.JAVA_VERSION
            targetCompatibility = RaidOs.JAVA_VERSION
        }
        configureKotlinJvmTarget()
        dependencies {
            add("testImplementation", libs.lib("kotlin-test"))
        }
    }
}
