package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ProjectApp
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.allRepos
import com.arkhins.akashic.vault.appList
import com.arkhins.akashic.vault.autoAppId

/*
 * The shape of a project, worked out in one place so every screen draws the same tree:
 *
 *   Project
 *   ├─ App (ctrlaps, ctr-api…)
 *   │  ├─ Repo · GitHub Actions ─ repository, each environment
 *   │  ├─ Hosting (Vercel project) ─ Production, Preview, Preview · branch
 *   │  ├─ .env files ─ alpha, beta, prod…
 *   │  ├─ Keystores
 *   │  └─ API keys and tokens
 *   └─ Shared
 *      ├─ Cloud (Firebase project, Windows app, other services) ─ their apps or environments
 *      ├─ .env files, keystores, API keys not tied to one app
 *
 * An item sits in its app when it names one; otherwise a Vercel set goes to the app hosted on
 * that Vercel project, and the rest to the app of its repo. Nothing here draws or saves.
 */

/** Where an item sits: a project, and in it one repo or ("" ) the project as a whole. */
data class Place(val projectId: String, val repo: String = "") {
    val inProject: Boolean get() = projectId.isNotEmpty()
}

/** Kinds that naturally belong to one repo, so a project with a single repo puts them there. */
fun Service.livesInRepo(): Boolean = this == Service.GITHUB || this == Service.ENV || this in Service.HOSTING

/**
 * One hosted thing with its environments as children: a Vercel project (Production, Preview…),
 * a Firebase project (its apps), a Windows app, an other service's project.
 */
class HostingNode(val service: Service, val name: String, val label: String, val sets: List<EnvFile>) {
    val key: String get() = "${service.id}:$label:$name".lowercase()
}

/** One app of a project and everything placed under it. */
class AppNode(
    val app: ProjectApp,
    /** True when the app is on the project's list; false when only an item names its repo. */
    val listed: Boolean,
    val actions: List<EnvFile>,
    val hosting: List<HostingNode>,
    val envFiles: List<EnvFile>,
    val keystores: List<KeystoreItem>,
    val apiKeys: List<ApiKeyItem>,
) {
    val id: String get() = app.id
    val name: String get() = app.name
    val repo: String get() = app.repo
    val count: Int get() = actions.size + hosting.sumOf { it.sets.size } + envFiles.size + keystores.size + apiKeys.size
    val isEmpty: Boolean get() = count == 0
    val sets: List<EnvFile> get() = actions + hosting.flatMap { it.sets } + envFiles
}

/** Everything of a project that isn't under one app. */
class ProjectWide(
    val cloud: List<HostingNode>,
    val envFiles: List<EnvFile>,
    val keystores: List<KeystoreItem>,
    val apiKeys: List<ApiKeyItem>,
) {
    val count: Int get() = cloud.sumOf { it.sets.size } + envFiles.size + keystores.size + apiKeys.size
    val isEmpty: Boolean get() = count == 0
}

class ProjectTree(val project: ProjectItem, val apps: List<AppNode>, val shared: ProjectWide) {
    val sets: List<EnvFile> get() = apps.flatMap { it.sets } + shared.cloud.flatMap { it.sets } + shared.envFiles
    val keystores: List<KeystoreItem> get() = apps.flatMap { it.keystores } + shared.keystores
    val apiKeys: List<ApiKeyItem> get() = apps.flatMap { it.apiKeys } + shared.apiKeys
    fun app(id: String): AppNode? = apps.firstOrNull { it.id == id }
    /** The app [idOrRepo] names: an app id, or the first app of that repo. */
    fun appFor(idOrRepo: String): AppNode? = app(idOrRepo) ?: apps.firstOrNull { it.repo.isNotBlank() && it.repo.equals(idOrRepo, true) }

    /**
     * The Vercel projects hosting [node]: the ones the app names, and connected ones ([linked],
     * name to repo) built from its repo that no other app claims.
     */
    fun vercelFor(node: AppNode, linked: List<Pair<String, String>>): List<String> =
        node.app.vercel + linked.filter { (name, repo) ->
            node.repo.isNotBlank() && repo.equals(node.repo, true) &&
                apps.none { a -> a.app.vercel.any { it.equals(name, true) } } &&
                apps.firstOrNull { it.repo.equals(repo, true) }?.id == node.id
        }.map { it.first }

    /** Connected Vercel projects that no app is hosted on. */
    fun sharedVercel(linked: List<Pair<String, String>>): List<String> =
        linked.filter { (name, repo) ->
            apps.none { a -> a.app.vercel.any { it.equals(name, true) } || a.repo.isNotBlank() && a.repo.equals(repo, true) }
        }.map { it.first }
}

object ProjectTrees {

    /** The repo of [project] an item with these facts sits under, "" for the project as a whole. */
    fun repoFor(project: ProjectItem, stored: String, service: Service?, githubRepo: String = ""): String {
        val repos = project.allRepos
        fun match(r: String) = repos.firstOrNull { it.equals(r, true) }
        // GitHub sets name their repo themselves.
        if (service == Service.GITHUB && githubRepo.isNotBlank()) return match(githubRepo) ?: githubRepo
        if (stored.isNotBlank()) return match(stored) ?: stored
        // Unplaced items of a repo kind go to the only repo, when there is just one.
        val repoKind = service?.livesInRepo() ?: true
        return if (repoKind && repos.size == 1) repos[0] else ""
    }

    fun repoOf(project: ProjectItem, set: EnvFile) = repoFor(project, set.repo, set.serviceKind, set.project)
    fun repoOf(project: ProjectItem, ks: KeystoreItem) = repoFor(project, ks.repo, null)
    fun repoOf(project: ProjectItem, key: ApiKeyItem) = repoFor(project, key.repo, Service.OTHER)

    /**
     * The tree of [project]. [vercelRepos] maps a connected Vercel project's name (lowercase) to
     * the repo it builds from, so its sets land in that repo's app.
     */
    fun build(
        project: ProjectItem, envs: List<EnvFile>, keystores: List<KeystoreItem>, apiKeys: List<ApiKeyItem>,
        vercelRepos: Map<String, String> = emptyMap(),
        /** Vercel project ids to their names: a set linked by id shows under its real project, whatever it's called. */
        vercelIds: Map<String, String> = emptyMap(),
    ): ProjectTree {
        fun vercelName(set: EnvFile) = set.remoteId.takeIf { it.isNotBlank() }?.let { vercelIds[it] } ?: set.project
        val sets = envs.filter { it.projectId == project.id }
        val stores = keystores.filter { it.projectId == project.id }
        val keys = apiKeys.filter { it.projectId == project.id }
        val apps = project.appList
        fun byRepo(r: String) = apps.firstOrNull { it.repo.isNotBlank() && it.repo.equals(r, true) }
        /** Repos only an item names, by their app id, kept with the item's spelling. */
        val extraRepos = mutableMapOf<String, String>()

        fun place(app: String, repo: String, vercelName: String?): String {
            if (app.isNotBlank() && apps.any { it.id == app }) return app
            if (vercelName != null) {
                apps.firstOrNull { a -> a.vercel.any { it.equals(vercelName, true) } }?.let { return it.id }
                vercelRepos[vercelName.lowercase()]?.let { r -> byRepo(r)?.let { return it.id } }
            }
            if (repo.isBlank()) return ""
            return byRepo(repo)?.id ?: autoAppId(repo).also { extraRepos.getOrPut(it) { repo } }
        }

        val setApp = sets.associateWith { place(it.app, repoOf(project, it), vercelName(it).takeIf { _ -> it.serviceKind == Service.VERCEL }) }
        val storeApp = stores.associateWith { place(it.app, repoOf(project, it), null) }
        val keyApp = keys.associateWith { place(it.app, repoOf(project, it), null) }

        val extra = extraRepos.entries.sortedBy { it.value.lowercase() }.map { (id, r) -> ProjectApp(id, r.substringAfter('/'), r) }
        val nodes = (apps.map { it to true } + extra.map { it to false }).map { (a, isListed) ->
            fun <T> mine(m: Map<T, String>) = m.filterValues { it == a.id }.keys.toList()
            val mySets = mine(setApp)
            AppNode(
                app = a, listed = isListed,
                actions = mySets.filter { it.serviceKind == Service.GITHUB }.sortedWith(compareBy({ it.environment != GITHUB_REPO_SCOPE && it.environment.isNotBlank() }, { it.environment.lowercase() })),
                hosting = hostingOf(mySets.filter { it.serviceKind != Service.GITHUB && it.serviceKind != Service.ENV }, ::vercelName),
                envFiles = mySets.filter { it.serviceKind == Service.ENV }.sortedWith(stageOrder),
                keystores = mine(storeApp).sortedBy { it.name.lowercase() },
                apiKeys = mine(keyApp).sortedWith(compareBy({ it.isToken }, { it.title.lowercase() })),
            )
        }

        val sharedSets = setApp.filterValues { it.isBlank() }.keys.toList()
        val shared = ProjectWide(
            cloud = hostingOf(sharedSets.filter { it.serviceKind != Service.ENV }, ::vercelName),
            envFiles = sharedSets.filter { it.serviceKind == Service.ENV }.sortedWith(stageOrder),
            keystores = storeApp.filterValues { it.isBlank() }.keys.sortedBy { it.name.lowercase() },
            apiKeys = keyApp.filterValues { it.isBlank() }.keys.sortedWith(compareBy({ it.isToken }, { it.title.lowercase() })),
        )
        return ProjectTree(project, nodes, shared)
    }

    /** Sets grouped by what they configure: one node per Vercel project, Firebase project, app or service. */
    fun hostingOf(sets: List<EnvFile>, nameOf: (EnvFile) -> String = { it.project }): List<HostingNode> =
        sets.groupBy { Triple(it.serviceKind, it.serviceLabel.lowercase(), nameOf(it).lowercase()) }
            .map { (k, list) ->
                HostingNode(k.first, nameOf(list.first()), list.first().serviceLabel, list.sortedWith(placeOrder))
            }
            .sortedWith(compareBy({ it.service.ordinal }, { it.label.lowercase() }, { it.name.lowercase() }))

    private val STAGES = listOf("alpha", "dev", "development", "local", "test", "beta", "staging", "preview", "prod", "production")
    private fun stageRank(e: String) = STAGES.indexOf(e.lowercase()).let { if (it < 0) 100 else it }
    private val stageOrder = compareBy<EnvFile>({ stageRank(it.environment) }, { it.environment.lowercase() }, { it.project.lowercase() })

    /** Production before Preview before branches; other services by their environment. */
    val placeOrder = compareBy<EnvFile>(
        { if (it.serviceKind == Service.VERCEL) when { it.environment == "production" -> 0; it.environment == "preview" -> 1; it.environment == "development" -> 3; else -> 2 } else stageRank(it.environment) },
        { it.environment.lowercase() },
    )
}

/** A child's name under its hosting node: "Production", "Preview · main", "Web app", "prod". */
fun EnvFile.childLabel(): String = when (serviceKind) {
    Service.VERCEL -> vercelPlaceLabel(environment).ifEmpty { "Every environment" }
    Service.GITHUB -> if (environment.isBlank() || environment == GITHUB_REPO_SCOPE) "Repository" else environment
    Service.FIREBASE -> label.ifBlank { when (environment) { "web" -> "Web app"; "android" -> "Android app"; "ios" -> "iOS app"; "admin" -> "Admin / server"; else -> environment.ifBlank { "Config" } } }
    Service.NETLIFY -> netlifyContextLabel(environment).ifBlank { "Values" }
    Service.SUPABASE -> environment.ifBlank { "Keys" }
    Service.CLOUDFLARE -> if (environment == "worker") "Worker" else environment.replaceFirstChar { it.uppercase() }.ifBlank { "Values" }
    else -> environment.ifBlank { "Values" }
}

/**
 * [hosting] plus an empty Vercel node for each of [vercelNames] (the Vercel projects built from
 * this repo) that has no saved sets yet, so the hosting shows before any variable is saved.
 */
fun ProjectTrees.withVercel(hosting: List<HostingNode>, vercelNames: List<String>): List<HostingNode> {
    val have = hosting.filter { it.service == Service.VERCEL }.map { it.name.lowercase() }.toSet()
    val more = vercelNames.distinctBy { it.lowercase() }.filter { it.lowercase() !in have }
        .map { HostingNode(Service.VERCEL, it, Service.VERCEL.label, emptyList()) }
    return (hosting + more).sortedWith(compareBy({ it.service.ordinal }, { it.label.lowercase() }, { it.name.lowercase() }))
}
