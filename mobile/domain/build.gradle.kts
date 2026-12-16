import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Business rules in plain Kotlin: models, repository interfaces and use cases. No framework,
// no Android, no GraphQL. Only :mobile:core.
plugins {
    kotlin("multiplatform")
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":mobile:core"))
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
        }
    }
}
