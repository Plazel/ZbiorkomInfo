pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google\\.(android|testing|firebase).*"); includeGroupByRegex("androidx.*") } }
        mavenCentral()
    }
}
rootProject.name = "ZbiorkomInfo"
include(":core")
// -PtylkoRdzen: sama logika (moduł core) – bez zestawu Android SDK
if (providers.gradleProperty("tylkoRdzen").orNull == null) include(":app")
