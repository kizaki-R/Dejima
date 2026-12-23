pluginManagement {
    repositories {
        google {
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Only these are published on JitPack alone. Nothing else may come from there.
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.topjohnwu.libsu")
                includeGroup("com.github.kizaki-R")
            }
        }
    }
}

rootProject.name = "Dejima"

include(":app")
include(":core:core-module-api")
include(":core:core-rom")
include(":core:core-safety")
include(":core:core-prefs")
include(":core:core-rootmodule")
include(":core:core-privilege")
include(":core:core-ui")
include(":features")
include(":xposed")
