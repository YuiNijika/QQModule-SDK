plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(project(":sdk:api"))
    api(project(":sdk:core"))
    testImplementation(project(":sdk:store"))
    testImplementation(project(":sdk:test"))
    testImplementation(libs.junit)
}
