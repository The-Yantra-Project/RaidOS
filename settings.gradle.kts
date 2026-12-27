pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "RaidOS"

include(":app")
include(":core:model", ":core:common", ":core:designsystem", ":core:location", ":core:map")
include(":domain:trip", ":domain:garage")
include(":data:db", ":data:telemetry", ":data:sync", ":data:sync-google", ":data:repo")
include(":bike:protocol", ":bike:link")
include(":nav:osm", ":nav:notify", ":nav:google")
include(":bridge:notifications", ":bridge:dnd", ":bridge:sos", ":bridge:actions")
include(":service:ride")
include(
    ":feature:onboarding",
    ":feature:ride",
    ":feature:history",
    ":feature:garage",
    ":feature:parking",
    ":feature:settings",
)
include(":tools:snoop")
include(":benchmark")
