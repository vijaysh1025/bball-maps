// Versions are in settings.gradle.kts. Loading them all here once keeps the modules on one classloader.
plugins {
    kotlin("jvm") apply false
    kotlin("multiplatform") apply false
    kotlin("plugin.serialization") apply false
    kotlin("plugin.compose") apply false
    id("org.jetbrains.compose") apply false
    id("com.android.application") apply false
    id("com.android.library") apply false
    id("com.apollographql.apollo") apply false
}
