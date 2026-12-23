import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Implements the domain's repositories over the backend's GraphQL API (Apollo).
// GraphQL types stay in here: everything leaving this module is a domain model.
plugins {
    kotlin("multiplatform")
    id("com.android.library")
    id("com.apollographql.apollo")
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":mobile:domain"))
            implementation("com.apollographql.apollo:apollo-runtime:4.3.1")
            implementation("com.apollographql.apollo:apollo-normalized-cache:4.3.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            // keeps the session token between launches (SharedPreferences / NSUserDefaults)
            implementation("com.russhwolf:multiplatform-settings-no-arg:1.3.0")
        }
    }
}

android {
    namespace = "dev.bballmaps.data"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

apollo {
    service("bballmaps") {
        packageName.set("dev.bballmaps.data.graphql")
        // The schema is exported from the running backend: see README.
        schemaFiles.from(rootProject.file("schema/schema.graphqls"))
    }
}
