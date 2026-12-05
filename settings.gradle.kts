// Where Gradle looks for plugins (pluginManagement) and libraries (dependencyResolutionManagement).
pluginManagement {
    repositories {
        google {
            // Only ask Google's repository for Google/AndroidX artifacts: faster and safer.
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Modules may not declare their own repositories: everything resolves from this list.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "due-north-launcher"
include(":app")
