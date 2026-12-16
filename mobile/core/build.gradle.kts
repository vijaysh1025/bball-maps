import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Shared building blocks with no dependencies of their own: result and error types.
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
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
