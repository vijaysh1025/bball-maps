pluginManagement {
    repositories {
        google()
        // Google's mirror of Maven Central, tried first: Central rate-limits CI and cloud builds (HTTP 429)
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        val kotlinVersion = "2.1.21"
        kotlin("jvm") version kotlinVersion
        kotlin("multiplatform") version kotlinVersion
        kotlin("plugin.serialization") version kotlinVersion
        kotlin("plugin.compose") version kotlinVersion
        id("org.jetbrains.compose") version "1.8.2"
        id("com.android.application") version "8.9.3"
        id("com.android.library") version "8.9.3"
        id("com.apollographql.apollo") version "4.3.1"
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "bball-maps"

include(":backend")
// -PbackendOnly (used by the Dockerfile) builds the server without the Android plugins and SDK.
if (providers.gradleProperty("backendOnly").isPresent) {
    // no such file: the root script would otherwise load the mobile plugins
    rootProject.buildFileName = "backend-only.gradle.kts"
} else {
    // Mobile app, in clean-architecture layers (see mobile/README.md):
    include(":mobile:core")
    include(":mobile:domain")
    include(":mobile:data")
    include(":mobile:designsystem")
    include(":mobile:presentation")
    include(":mobile:composeApp")
}
