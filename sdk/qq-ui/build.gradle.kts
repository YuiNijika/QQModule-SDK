plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.yuinijika.qqmodulesdk.qq.ui"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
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
    implementation(project(":sdk:qq"))
    implementation(libs.dexmaker)
    testImplementation(project(":sdk:test"))
    testImplementation(libs.junit)
}
