plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.yuinijika.qqmodulesdk.runtime"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":sdk:api"))
    api(project(":sdk:hook"))
    api(project(":sdk:core"))
    api(project(":sdk:event"))
    api(project(":sdk:store"))
    api(project(":sdk:feature"))
    api(project(":sdk:task"))
    api(libs.coroutines.core)
    api(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(project(":sdk:test"))
}
