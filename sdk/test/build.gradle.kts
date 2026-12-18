plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(project(":sdk:api"))
    api(project(":sdk:hook"))
    testImplementation(libs.junit)
}
