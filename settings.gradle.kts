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
rootProject.name = "gym-tracker"

include(":app")
include(":core:model")
include(":core:data")
include(":core:device")
include(":core:ui")
include(":core:gymengine")
include(":core:updater")
include(":feature:home")
include(":feature:plan")
include(":feature:training")
include(":feature:exercises")
include(":feature:stats")
include(":feature:supplements")
include(":feature:gym")
include(":feature:settings")
