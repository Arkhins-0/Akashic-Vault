import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

kotlin { jvmToolchain(17) }

// The commit a build was made from, as build metadata after the version: 1.0.0+a347d5f
// ("a" for Android, "w" for Windows). "local" where git isn't there.
val commit: String = runCatching {
    providers.exec { commandLine("git", "rev-parse", "--short=7", "HEAD") }.standardOutput.asText.get().trim()
}.getOrNull()?.takeIf { it.matches(Regex("[0-9a-f]{7,12}")) } ?: "local"

android {
    namespace = "com.arkhins.akashic"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.arkhins.akashic"
        minSdk = 29 // Android 10. The passkey provider (step 5) is limited to Android 14+.
        targetSdk = 35
        // Three numbers; each build adds the commit it came from: 1.0.0+a347d5f, 1.0.0-beta+a347d5f.
        // Raise versionCode with every build you publish: the updater compares it.
        versionCode = 20
        versionName = "1.4.7"
    }
    // The release signing key, from local.properties next to settings.gradle.kts (never committed),
    // beside sdk.dir and github.clientId, so one file holds everything that is this computer's own:
    //   storeFile=C:/path/to/akashic-release.jks
    //   storePassword=…
    //   keyAlias=…
    //   keyPassword=…
    // Without it, beta and release builds are signed with the debug key so they still install.
    val signingProps = rootProject.file("local.properties").takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }
    }?.takeIf { p -> listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { !p.getProperty(it).isNullOrBlank() } }
    signingConfigs {
        if (signingProps != null) {
            create("release") {
                storeFile = rootProject.file(signingProps.getProperty("storeFile")) // relative paths start at the project root
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }
    val releaseSigning = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")

    // Three apps side by side, each its own Firebase Android app:
    //   alpha   com.arkhins.akashic.alpha  — the test build: debuggable, never locks, opens by itself
    //   beta    com.arkhins.akashic.beta   — a release build for trying before release: locks like release
    //   release com.arkhins.akashic
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".alpha"
            versionNameSuffix = "-alpha+a$commit"
            // The same key as beta and release, so Google and Firebase know all three by one SHA-1.
            signingConfig = releaseSigning
            manifestPlaceholders["appLabel"] = "Akashic α"
            manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher_alpha"
            resValue("drawable", "splash_icon_channel", "@drawable/splash_icon_alpha")
            resValue("drawable", "launcher_background_channel", "@drawable/ic_launcher_alpha_background")
            // Screenshots and screen recording allowed, to check screens while testing.
            buildConfigField("boolean", "BLOCK_SCREENSHOTS", "false")
        }
        getByName("release") {
            versionNameSuffix = "+a$commit"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
            manifestPlaceholders["appLabel"] = "Akashic"
            manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher"
            resValue("drawable", "splash_icon_channel", "@drawable/splash_icon")
            resValue("drawable", "launcher_background_channel", "@drawable/ic_launcher_background")
            // No screenshots, screen recording or recent-apps preview of the vault.
            buildConfigField("boolean", "BLOCK_SCREENSHOTS", "true")
        }
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta+a$commit"
            matchingFallbacks += listOf("release")
            signingConfig = releaseSigning
            manifestPlaceholders["appLabel"] = "Akashic β"
            manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher_beta"
            resValue("drawable", "splash_icon_channel", "@drawable/splash_icon_beta")
            resValue("drawable", "launcher_background_channel", "@drawable/ic_launcher_beta_background")
            // The beta allows screenshots, like the alpha, so testers can show what they see.
            buildConfigField("boolean", "BLOCK_SCREENSHOTS", "false")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            // Bouncy Castle ships multi-release and OSGi metadata that clashes between jars.
            excludes += listOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// akashic-release.apk and akashic-beta.apk: the names the in-app updater looks for on GitHub Releases.
base { archivesName.set("akashic") }

dependencies {
    implementation(project(":shared"))
    // The hourly check: Android wakes the app about once an hour, also after a restart of the device.
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // Autofill: a saved login as a chip on the keyboard's strip (Android 11 and later).
    implementation("androidx.autofill:autofill:1.1.0")
    // Passkeys: Akashic as the device's passkey manager (Android 14 and later).
    implementation("androidx.credentials:credentials:1.3.0")
}
