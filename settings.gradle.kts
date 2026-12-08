pluginManagement {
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

rootProject.name = "insta360-remote"

include(
    ":app-mobile",
    ":app-wear",
    ":core-domain",
    ":core-protocol",
    ":core-bluetooth",
    ":core-location",
    ":core-storage",
    ":core-sync",
    ":core-runtime",
    ":core-testing",
)
