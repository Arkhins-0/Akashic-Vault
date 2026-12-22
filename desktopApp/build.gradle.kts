plugins {
    kotlin("jvm")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.1")
}

// The commit a build was made from, as build metadata after the version: 1.0.0+w347d5f
// ("a" for Android, "w" for Windows). "local" where git isn't there.
val commit: String = runCatching {
    providers.exec { commandLine("git", "rev-parse", "--short=7", "HEAD") }.standardOutput.asText.get().trim()
}.getOrNull()?.takeIf { it.matches(Regex("[0-9a-f]{7,12}")) } ?: "local"

// The same version as the Android app (its versionName), so What's new and the updater agree on both.
val appVersion = Regex("versionName = \"([0-9.]+)").find(rootProject.file("androidApp/build.gradle.kts").readText())?.groupValues?.get(1) ?: "1.0.0"

compose.desktop {
    application {
        mainClass = "com.arkhins.akashic.desktop.MainKt"
        // For a test run: -Pakashic.data=<folder> keeps it away from the real vault.
        listOf("akashic.data").forEach { name -> (findProperty(name) as String?)?.let { jvmArgs += "-D$name=$it" } }
        jvmArgs += "-Dakashic.version=$appVersion+w$commit"
        nativeDistributions {
            // DesktopHttp (GitHub's PATCH requests) uses java.net.http, which isn't in the default runtime.
            // PDFBox (drawing a kept PDF for the A4 copies) logs through java.logging.
            modules("java.net.http", "java.logging")
            packageName = "Akashic Vault"
            packageVersion = appVersion
            vendor = "Arkhins"
        }
    }
}
