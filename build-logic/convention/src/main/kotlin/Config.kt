import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptions
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

/** Build constants shared by every RaidOS module. */
object RaidOs {
    const val APPLICATION_ID = "io.github.the_yantra_project.raidos"

    // Code namespace stays put so the installed id can follow the GitHub owner without moving every package.
    const val NAMESPACE = "dev.yantra.raidos"
    const val COMPILE_SDK = 37
    const val COMPILE_SDK_MINOR = 2
    const val TARGET_SDK = 36
    const val MIN_SDK = 34
    val JAVA_VERSION = JavaVersion.VERSION_17
    val JVM_TARGET = JvmTarget.JVM_17
}

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String) = findLibrary(alias).get()

/**
 * Derives a module's namespace from its Gradle path.
 *
 * Returns:
 *     For `:feature:ride`, `dev.yantra.raidos.feature.ride`.
 */
internal fun Project.raidOsNamespace(): String = RaidOs.NAMESPACE + path.replace(':', '.').replace('-', '_')

internal fun Project.configureKotlinJvmTarget() {
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        (compilerOptions as? KotlinJvmCompilerOptions)?.jvmTarget?.set(RaidOs.JVM_TARGET)
    }
}
