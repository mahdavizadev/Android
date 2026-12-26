pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // PREFER_SETTINGS (instead of FAIL_ON_PROJECT_REPOS): a plugin that adds its own
    // project repository can no longer break the build; everything still resolves
    // from the two repositories below.
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "mcq-books"
include(":app", ":facts-regex-test", ":facts-regex-shared")
