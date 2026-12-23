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

rootProject.name = "TheGlobe"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")

// Core layers
include(":core:model")
include(":core:network")
include(":core:database")
include(":core:datastore")
include(":core:domain")
include(":core:designsystem")
include(":core:ui")
include(":core:testing")

// Feature modules (one per service/domain — builds in parallel, independently toggleable)
include(":feature:onboarding")
include(":feature:dashboard")
include(":feature:activity")
include(":feature:search")
include(":feature:sonarr")
include(":feature:radarr")
include(":feature:lidarr")
include(":feature:prowlarr")
include(":feature:downloads")
include(":feature:seerr")
include(":feature:media")
include(":feature:settings")

// Optional Bazarr module
if (providers.gradleProperty("theglobe.enableBazarr").orElse("true").get().toBoolean()) {
    include(":feature:bazarr")
}

// Home-screen Glance widgets
include(":widget")

// Performance & profiling modules
include(":benchmark")
include(":microbenchmark")
