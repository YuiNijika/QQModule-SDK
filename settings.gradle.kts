enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "qq-module-sdk"

include(
    ":sdk:api",
    ":sdk:hook",
    ":sdk:event",
    ":sdk:core",
    ":sdk:store",
    ":sdk:feature",
    ":sdk:test",
)
