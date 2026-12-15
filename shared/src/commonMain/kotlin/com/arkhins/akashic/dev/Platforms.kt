package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.ProjectItem

/** What an app is built for. Each brings its own files: where its values live and what signs it. */
enum class AppPlatform(val id: String, val label: String) {
    WEB("web", "Web"),
    ANDROID("android", "Android"),
    APPLE("ios", "iOS and macOS"),
    WINDOWS("windows", "Windows"),
    LINUX("linux", "Linux and servers"),
    FLUTTER("flutter", "Flutter");

    companion object {
        fun of(id: String): AppPlatform? = entries.firstOrNull { it.id == id }
    }
}

/** One thing an app of a platform usually keeps. */
enum class NeedKind(val label: String, /** What it is for, in a few words. */ val detail: String) {
    DOTENV(".env file", "Its values on a computer or server"),
    HOSTING("Hosting", "Where it runs"),
    PROPERTIES("local.properties", "Keys the Gradle build reads"),
    KEYSTORE("Keystore", "Signs the app for Play"),
    XCCONFIG(".xcconfig", "Keys the Xcode build reads"),
    APPLE_CERT("Apple certificate", "The .p12 that signs the app"),
    PROFILE("Provisioning profile", "Says which app and devices"),
    APPLE_KEY("App Store Connect key", "The .p8 that uploads builds"),
    WINDOWS_CERT("Windows certificate", "The .pfx that signs the installer"),
    JSON("JSON config", "For --dart-define-from-file"),
}

/** A thing an app's platforms call for, and how many of it the app has. */
class Need(val kind: NeedKind, val platform: AppPlatform, val have: Int) {
    val met: Boolean get() = have > 0
}

object Platforms {
    /** The platforms saved for the app [appId] of [project], in the usual order. */
    fun of(project: ProjectItem, appId: String): List<AppPlatform> = of(project.platforms[appId].orEmpty())

    fun of(ids: List<String>): List<AppPlatform> = AppPlatform.entries.filter { it.id in ids }

    /** [project] with the platforms of one app set; an empty list forgets them. */
    fun with(project: ProjectItem, appId: String, platforms: List<AppPlatform>): ProjectItem =
        project.copy(platforms = if (platforms.isEmpty()) project.platforms - appId else project.platforms + (appId to AppPlatform.entries.filter { it in platforms }.map { it.id }))

    private val WEB_CONFIG = Regex("""(next|vite|nuxt|astro|svelte|remix|gatsby|angular|webpack)\.config\.[a-z]+|angular\.json|vercel\.json|netlify\.toml|wrangler\.(toml|jsonc?)|index\.html""")

    /**
     * What a repo is built for, from the names at its top (a folder's name ends in "/"). Only what
     * the names plainly say: a Gradle project with an app folder is Android, an Xcode project is
     * Apple, and so on. Nothing is read inside the files.
     */
    fun detect(names: List<String>): List<AppPlatform> {
        val all = names.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val dirs = all.filter { it.endsWith("/") }.map { it.removeSuffix("/") }.toSet()
        val files = all.filterNot { it.endsWith("/") }.toSet()
        val any = files + dirs
        fun file(vararg n: String) = n.any { it in files }
        fun dir(vararg n: String) = n.any { it in dirs }
        val gradle = file("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts")
        val flutter = file("pubspec.yaml")
        val node = file("package.json")
        // React Native and Expo: a JavaScript project with native folders, or Expo's own config.
        val native = node && (dir("android") && dir("ios") || file("eas.json", "metro.config.js", "app.config.js", "app.config.ts"))
        val tauri = dir("src-tauri")
        val electron = file("electron-builder.yml", "electron-builder.json", "electron-builder.json5", "forge.config.js", "forge.config.ts")
        val found = buildSet {
            if (gradle && dir("app", "androidapp", "android", "composeapp") || flutter && dir("android") || native && (dir("android") || !dir("ios"))) add(AppPlatform.ANDROID)
            if (any.any { it.endsWith(".xcodeproj") || it.endsWith(".xcworkspace") } || file("podfile", "package.swift") || dir("iosapp") ||
                flutter && dir("ios", "macos") || native && (dir("ios") || !dir("android"))) add(AppPlatform.APPLE)
            if (files.any { it.endsWith(".sln") || it.endsWith(".csproj") || it.endsWith(".vcxproj") || it.endsWith(".wixproj") } || flutter && dir("windows") ||
                gradle && dir("desktopapp") || tauri || electron) add(AppPlatform.WINDOWS)
            if (file("dockerfile", "docker-compose.yml", "docker-compose.yaml", "compose.yml", "compose.yaml", "go.mod", "requirements.txt", "pyproject.toml", "procfile", "fly.toml", "render.yaml") ||
                file("cargo.toml") && !tauri || flutter && dir("linux")) add(AppPlatform.LINUX)
            if (node && !native && !electron || files.any { WEB_CONFIG.matches(it) } || flutter && dir("web")) add(AppPlatform.WEB)
            if (flutter) add(AppPlatform.FLUTTER)
        }
        return AppPlatform.entries.filter { it in found }
    }

    /** What the things already in an app say it is built for, for an app nobody has said anything about. */
    fun fromItems(node: AppNode): List<AppPlatform> {
        val found = buildSet {
            if (node.hosting.any { it.service in Service.HOSTING }) add(AppPlatform.WEB)
            val firebase = node.hosting.filter { it.service == Service.FIREBASE }.flatMap { it.sets }.map { it.environment }
            if ("web" in firebase) add(AppPlatform.WEB)
            if ("android" in firebase || node.keystores.any { it.signing == SigningKind.KEYSTORE } || node.envFiles.any { it.envFormat == EnvFormat.PROPERTIES }) add(AppPlatform.ANDROID)
            if ("ios" in firebase || node.keystores.any { it.signing.short == "Apple" } || node.envFiles.any { it.envFormat == EnvFormat.XCCONFIG }) add(AppPlatform.APPLE)
            if (node.hosting.any { it.service == Service.WINDOWS } || node.keystores.any { it.signing == SigningKind.WINDOWS_CERT }) add(AppPlatform.WINDOWS)
        }
        return AppPlatform.entries.filter { it in found }
    }

    private fun wants(p: AppPlatform): List<NeedKind> = when (p) {
        AppPlatform.WEB -> listOf(NeedKind.DOTENV, NeedKind.HOSTING)
        AppPlatform.ANDROID -> listOf(NeedKind.PROPERTIES, NeedKind.KEYSTORE)
        AppPlatform.APPLE -> listOf(NeedKind.XCCONFIG, NeedKind.APPLE_CERT, NeedKind.PROFILE, NeedKind.APPLE_KEY)
        AppPlatform.WINDOWS -> listOf(NeedKind.WINDOWS_CERT)
        AppPlatform.LINUX -> listOf(NeedKind.DOTENV)
        AppPlatform.FLUTTER -> listOf(NeedKind.JSON)
    }

    /** How many of [kind] the app holds. */
    fun count(kind: NeedKind, node: AppNode): Int = when (kind) {
        NeedKind.DOTENV -> node.envFiles.count { it.envFormat == EnvFormat.DOTENV }
        NeedKind.HOSTING -> node.hosting.count { it.service in Service.HOSTING }
        NeedKind.PROPERTIES -> node.envFiles.count { it.envFormat == EnvFormat.PROPERTIES }
        NeedKind.XCCONFIG -> node.envFiles.count { it.envFormat == EnvFormat.XCCONFIG }
        NeedKind.JSON -> node.envFiles.count { it.envFormat == EnvFormat.JSON }
        NeedKind.KEYSTORE -> node.keystores.count { it.signing == SigningKind.KEYSTORE }
        NeedKind.APPLE_CERT -> node.keystores.count { it.signing == SigningKind.APPLE_CERT }
        NeedKind.PROFILE -> node.keystores.count { it.signing == SigningKind.PROFILE }
        NeedKind.APPLE_KEY -> node.keystores.count { it.signing == SigningKind.APPLE_KEY }
        NeedKind.WINDOWS_CERT -> node.keystores.count { it.signing == SigningKind.WINDOWS_CERT }
    }

    /** What an app built for [platforms] usually keeps, each once (under the first platform that wants it), with what is there. */
    fun needs(platforms: List<AppPlatform>, node: AppNode): List<Need> {
        val seen = mutableSetOf<NeedKind>()
        return AppPlatform.entries.filter { it in platforms }.flatMap { p -> wants(p).filter { seen.add(it) }.map { Need(it, p, count(it, node)) } }
    }
}
