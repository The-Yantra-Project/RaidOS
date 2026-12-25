import org.gradle.api.Project

/**
 * App version derived from the latest `vX.Y.Z` git tag; the tag is the single source of truth.
 *
 * Attributes:
 *     name: SemVer string, e.g. `0.3.1`. `0.0.0` when the repo has no tag yet.
 *     code: Monotonic Play version code, `major * 1_000_000 + minor * 1_000 + patch`.
 */
data class GitVersion(val name: String, val code: Int)

private val SEMVER_TAG = Regex("""^v(\d+)\.(\d+)\.(\d+)$""")

/** Reads the nearest release tag at configuration time, in a configuration-cache-safe way. */
internal fun Project.gitVersion(): GitVersion {
    val tag = providers.exec {
        commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v[0-9]*.[0-9]*.[0-9]*")
        workingDir = rootDir
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
    val (major, minor, patch) = SEMVER_TAG.matchEntire(tag)?.destructured?.toList()?.map(String::toInt)
        ?: listOf(0, 0, 0)
    require(minor < 1_000 && patch < 1_000) { "minor and patch must stay below 1000 to keep versionCode ordered" }
    return GitVersion("$major.$minor.$patch", major * 1_000_000 + minor * 1_000 + patch)
}
