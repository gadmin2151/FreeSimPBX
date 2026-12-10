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
        maven("https://jitpack.io") {
            content {
                includeModule("com.github.MuntashirAkon", "libadb-android")
                includeModule("com.github.MuntashirAkon.spake2-java", "spake2-android")
            }
        }
    }
}

rootProject.name = "FreeSimPBX"

// Pure JVM modules (no Android dependency; unit-testable on the host)
include(":voice-api")
include(":sip")
include(":gateway")

// Android modules
include(":telephony")
include(":privileged")
include(":app")
include(":phone")
