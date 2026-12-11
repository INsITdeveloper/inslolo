plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "com.ins.inslolo"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ins.inslolo"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions.jvmTarget = "17"
}

dependencies {
    implementation(project(":engine")) {
        exclude(group = "org.json", module = "json")
    }
}
