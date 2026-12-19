pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        // Official Onyx (Boox) SDK repo, for the raw-ink path.
        maven { url = uri("https://repo.boox.com/repository/maven-public/") }
    }
}
rootProject.name = "HandwritingFlashcards"
include(":app")
