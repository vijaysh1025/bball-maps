pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "bball-maps"

include(":backend")
// Mobile app, in clean-architecture layers (see mobile/README.md):
include(":mobile:core")
include(":mobile:domain")
include(":mobile:data")
include(":mobile:designsystem")
include(":mobile:presentation")
include(":mobile:composeApp")
