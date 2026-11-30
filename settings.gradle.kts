pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
        // JitPack hosts the NewPipe Extractor (YouTube) library
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "Projectnativity"
include(":sample")
include(":api")
