plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(project(":sdk:api"))
    testImplementation(project(":sdk:test"))
    testImplementation(libs.junit)
}
