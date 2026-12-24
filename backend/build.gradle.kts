plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("dev.bballmaps.MainKt")
}

// Run from the backend folder so relative paths like data/raw land in backend/data.
tasks.named<JavaExec>("run") {
    workingDir = projectDir
}

val ktor = "3.0.3"

dependencies {
    implementation("io.ktor:ktor-server-core:$ktor")
    implementation("io.ktor:ktor-server-netty:$ktor")
    implementation("io.ktor:ktor-server-body-limit:$ktor")
    implementation("io.ktor:ktor-client-core:$ktor")
    implementation("io.ktor:ktor-client-cio:$ktor")
    implementation("com.expediagroup:graphql-kotlin-ktor-server:9.0.0")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")

    implementation("org.postgresql:postgresql:42.7.5")
    implementation("com.zaxxer:HikariCP:6.3.0")
    implementation("org.flywaydb:flyway-core:11.8.2")
    implementation("org.flywaydb:flyway-database-postgresql:11.8.2")
    implementation("com.github.ben-manes.caffeine:caffeine:3.2.0")
    implementation("ch.qos.logback:logback-classic:1.5.18")
    implementation("com.anthropic:anthropic-java:3.19.0")

    implementation("org.eclipse.angus:angus-mail:2.0.5")

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
