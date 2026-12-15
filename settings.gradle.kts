pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        kotlin("multiplatform") version "2.1.20"
        kotlin("android") version "2.1.20"
        kotlin("jvm") version "2.1.20"
        kotlin("plugin.serialization") version "2.1.20"
        kotlin("plugin.compose") version "2.1.20"
        id("com.android.application") version "8.5.2"
        id("com.android.library") version "8.5.2"
        id("org.jetbrains.compose") version "1.8.2"
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "akashic-vault"
include(":shared", ":androidApp", ":desktopApp")
