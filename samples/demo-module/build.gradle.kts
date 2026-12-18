plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.yuinijika.qqmodulesdk.demo"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yuinijika.qqmodulesdk.demo"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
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
    implementation(project(":sdk:api"))
    implementation(project(":sdk:hook"))
    implementation(project(":sdk:event"))
    implementation(project(":sdk:core"))
    implementation(project(":sdk:store"))
    implementation(project(":sdk:store-android"))
    implementation(project(":sdk:qq"))
    implementation(project(":sdk:qq-ui"))
    implementation(project(":sdk:qq-protocol"))
    implementation(project(":sdk:task"))
    implementation(project(":sdk:dexkit"))
    implementation(project(":sdk:feature"))
    implementation(project(":sdk:runtime"))
    implementation(project(":sdk:hook-legacy"))
    implementation(project(":sdk:annotations"))
    ksp(project(":sdk:processor"))
    compileOnly(libs.xposed.api)
}
