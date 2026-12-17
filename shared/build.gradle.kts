import java.util.Properties
plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("com.android.library")
    id("org.jetbrains.compose")
}

kotlin {
    androidTarget()
    jvm("desktop")
    jvmToolchain(17)
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }

    sourceSets {
        val commonMain by getting {
            dependencies {
                api(compose.runtime)
                api(compose.foundation)
                api(compose.ui)
                api(compose.material3)
                api(compose.materialIconsExtended)
                api(compose.components.resources)
                api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.1")
                api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
            }
        }
        val commonTest by getting {
            dependencies { implementation(kotlin("test")) }
        }
        // Code that runs on any JVM: Android and the Windows desktop app.
        val jvmShared by creating {
            dependsOn(commonMain)
            dependencies {
                // Argon2id. Android's own copy of Bouncy Castle is renamed, so this does not clash.
                implementation("org.bouncycastle:bcprov-jdk18on:1.79")
                // Signs the self-signed certificate of a key made in the app.
                implementation("org.bouncycastle:bcpkix-jdk18on:1.79")
                // Reads a QR code on the desktop, and draws one to pay a UPI ID on both.
                implementation("com.google.zxing:core:3.5.3")
                // Opens the JPEG 2000 photo inside an Aadhaar Secure QR (pure Java, Apache 2.0); only its decoder is used.
                implementation("edu.ucar:jj2000:5.2")
            }
        }
        val androidMain by getting {
            dependsOn(jvmShared)
            dependencies {
                api("androidx.activity:activity-compose:1.10.1")
                api("androidx.biometric:biometric:1.1.0")
                // Sign in with Google: the account picker, giving a Google ID token for Firebase.
                implementation("androidx.credentials:credentials:1.3.0")
                implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
                // Google's authorization screen, for a read-only Firebase token.
                implementation("com.google.android.gms:play-services-auth:21.2.0")
                implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
                implementation("androidx.camera:camera-camera2:1.4.2")
                implementation("androidx.camera:camera-lifecycle:1.4.2")
                implementation("androidx.camera:camera-view:1.4.2")
                implementation("com.google.mlkit:barcode-scanning:17.3.0")
                // Draws an uploaded SVG into the small PNG an icon is kept as. Android has no SVG reader of its own.
                implementation("com.caverock:androidsvg-aar:1.4")
            }
        }
        val desktopMain by getting {
            dependsOn(jvmShared)
            dependencies {
                implementation(compose.desktop.common)
                // Draws a kept PDF's pages for the A4 copies; Android has its own PDF reader.
                implementation("org.apache.pdfbox:pdfbox:3.0.3")
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(compose.desktop.currentOs) // renders screens to PNG in ScreenshotTest
            }
        }
    }
}

// The test run draws many screens: a small heap that gives memory back, so it fits beside the build on a small PC.
tasks.withType<Test>().configureEach {
    maxHeapSize = "640m"
    jvmArgs("-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Xss1m")
}

compose.resources {
    packageOfResClass = "com.arkhins.akashic.res"
    publicResClass = true
    generateResClass = always
}

android {
    namespace = "com.arkhins.akashic.shared"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    buildFeatures { compose = true }
}

// ---- Firebase settings, read at build time ----
// androidApp/google-services.json (one file holding the alpha, beta and release Android apps) and
// firebase-web.json (the web app's firebaseConfig, used by the Windows app) become constants in
// FirebaseBuildConfig. Neither file is secret, but neither is committed. Without them the app
// builds and runs; sign-in just says Firebase isn't set up.
val firebaseGenDir = layout.buildDirectory.dir("generated/firebase/kotlin")
run {
    fun lit(s: String?) = if (s == null) "null" else "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$") + "\""
    val slurper = groovy.json.JsonSlurper()
    val gs = rootProject.file("androidApp/google-services.json").takeIf { it.exists() }
    val web = rootProject.file("firebase-web.json").takeIf { it.exists() }
    var projectId: String? = null
    val apps = mutableListOf<Triple<String, String, String>>() // package, apiKey, appId
    var googleClientId: String? = null // the "web client" Google sign-in asks for ID tokens with
    if (gs != null) {
        @Suppress("UNCHECKED_CAST")
        val root = slurper.parse(gs) as Map<String, Any?>
        projectId = (root["project_info"] as? Map<*, *>)?.get("project_id") as? String
        (root["client"] as? List<*>)?.forEach { c ->
            val client = c as? Map<*, *> ?: return@forEach
            val info = client["client_info"] as? Map<*, *>
            val pkg = (info?.get("android_client_info") as? Map<*, *>)?.get("package_name") as? String ?: return@forEach
            val appId = info["mobilesdk_app_id"] as? String ?: ""
            val key = ((client["api_key"] as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("current_key") as? String ?: return@forEach
            apps += Triple(pkg, key, appId)
            (client["oauth_client"] as? List<*>)?.forEach { o ->
                val oc = o as? Map<*, *> ?: return@forEach
                if (googleClientId == null && (oc["client_type"] as? Number)?.toInt() == 3) googleClientId = oc["client_id"] as? String
            }
        }
    }
    var webKey: String? = null
    var webAppId: String? = null
    var authDomain: String? = null
    if (web != null) {
        val m = slurper.parse(web) as Map<*, *>
        webKey = m["apiKey"] as? String
        webAppId = m["appId"] as? String
        authDomain = m["authDomain"] as? String
        if (projectId == null) projectId = m["projectId"] as? String
    }
    val text = buildString {
        appendLine("package com.arkhins.akashic.sync")
        appendLine()
        appendLine("// Made by shared/build.gradle.kts from google-services.json and firebase-web.json. Don't edit.")
        appendLine("internal object FirebaseBuildConfig {")
        appendLine("    val projectId: String? = ${lit(projectId)}")
        appendLine("    /** Android package name to (API key, app ID). */")
        appendLine("    val androidApps: Map<String, Pair<String, String>> = mapOf(")
        apps.forEach { (p, k, a) -> appendLine("        ${lit(p)} to (${lit(k)} to ${lit(a)}),") }
        appendLine("    )")
        appendLine("    val webApiKey: String? = ${lit(webKey)}")
        appendLine("    val webAppId: String? = ${lit(webAppId)}")
        appendLine("    val authDomain: String? = ${lit(authDomain)}")
        appendLine("    /** The web OAuth client, for Google sign-in; null until Google sign-in is turned on in Firebase. */")
        appendLine("    val googleClientId: String? = ${lit(googleClientId)}")
        appendLine("}")
    }
    val out = firebaseGenDir.get().file("com/arkhins/akashic/sync/FirebaseBuildConfig.kt").asFile
    if (!out.exists() || out.readText() != text) { out.parentFile.mkdirs(); out.writeText(text) }

    // ---- GitHub sign-in ----
    // The client ID of the GitHub OAuth app (device flow, no client secret). Not secret, but not
    // committed: github.clientId in local.properties, or -Pgithub.clientId / gradle.properties, or
    // the GITHUB_CLIENT_ID environment variable. Without it the GitHub row says it isn't set up.
    val localProps = Properties().apply {
        rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { load(it) }
    }
    val githubClientId = (localProps.getProperty("github.clientId")
        ?: providers.gradleProperty("github.clientId").orNull
        ?: System.getenv("GITHUB_CLIENT_ID"))?.trim()?.takeIf { it.isNotEmpty() }
    val ghText = buildString {
        appendLine("package com.arkhins.akashic.sync")
        appendLine()
        appendLine("// Made by shared/build.gradle.kts from github.clientId (local.properties or a Gradle property). Don't edit.")
        appendLine("internal object GitHubBuildConfig {")
        appendLine("    /** The GitHub OAuth app's client ID for the device flow; null when this build has none. */")
        appendLine("    val clientId: String? = ${lit(githubClientId)}")
        appendLine("}")
    }
    val ghOut = firebaseGenDir.get().file("com/arkhins/akashic/sync/GitHubBuildConfig.kt").asFile
    if (!ghOut.exists() || ghOut.readText() != ghText) { ghOut.parentFile.mkdirs(); ghOut.writeText(ghText) }
}
kotlin.sourceSets.getByName("commonMain").kotlin.srcDir(firebaseGenDir)
