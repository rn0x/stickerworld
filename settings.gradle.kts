pluginManagement {
    includeBuild("build-logic")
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
    }
}

rootProject.name = "StickerWorld"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(
    ":app",
    ":benchmark",
    ":core:common",
    ":core:fonts",
    ":core:model",
    ":core:designsystem",
    ":core:database",
    ":core:datastore",
    ":core:media",
    ":core:native",
    ":core:sticker-spec",
    ":core:pack-format",
    ":core:whatsapp",
    ":core:ads",
    ":data",
    ":domain",
    ":feature:home",
    ":feature:library",
    ":feature:editor",
    ":feature:audio",
    ":feature:packdetail",
    ":feature:importexport",
    ":feature:discover",
    ":feature:settings",
)
