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
        maven("https://api.xposed.info/") {
            content { includeGroup("de.robv.android.xposed") }
        }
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
    ":sdk:store-android",
    ":sdk:qq",
    ":sdk:qq-ui",
    ":sdk:qq-protocol",
    ":sdk:task",
    ":sdk:dexkit",
    ":sdk:stubs",
    ":sdk:hook-legacy",
    ":sdk:hook-libxposed",
    ":sdk:runtime",
    ":sdk:annotations",
    ":sdk:processor",
    ":samples:demo-module",
)
