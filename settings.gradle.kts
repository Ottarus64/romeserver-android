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

rootProject.name = "romeserver-android"
include(":app")
// Linux-App (Compose Desktop) – teilt Daten, Logik und Bildschirme mit Android über shared/
include(":desktop")
