plugins {
    `java-library`
    kotlin("jvm")
    kotlin("plugin.serialization")
}

group = "focusstack"
version = "0.4.0"

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":engine"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "skipped", "failed") }
}
