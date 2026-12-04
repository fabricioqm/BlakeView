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

rootProject.name = "BlakeView"

include(":app")
include(":core:model")
include(":core:database")
include(":core:data")
include(":core:designsystem")
include(":core:ui")
include(":feature:onboarding")
include(":feature:timeline")
include(":feature:albums")
include(":feature:viewer")
include(":feature:search")
include(":feature:trash")
include(":feature:tools")
include(":feature:settings")
