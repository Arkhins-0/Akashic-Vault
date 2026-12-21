package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile

/**
 * The environments of one Vercel project or GitHub repo, each kept as its own set: Production,
 * Preview, Preview · branch and Development for Vercel; Repository and each GitHub environment.
 */
object SetPlaces {
    /** Sets that are other environments of the same Vercel project or repo as [set], [set] included, in order. */
    fun siblings(set: EnvFile, all: List<EnvFile>): List<EnvFile> =
        all.filter {
            it.kind == set.kind && it.project.equals(set.project, true) && it.envFormat == set.envFormat &&
                // gradle.properties and local.properties are two files, not two stages of one.
                EnvFormats.customName(it).equals(EnvFormats.customName(set), true) &&
                it.service.equals(set.service, true) && it.projectId == set.projectId && nearRepo(it.repo, set.repo)
        }.sortedWith(ProjectTrees.placeOrder)

    /** Two sets under different repos of a project are not each other's environments; one kept for the whole project goes with any. */
    private fun nearRepo(a: String, b: String) = a.isBlank() || b.isBlank() || a.equals(b, true)

    /**
     * Whether a set saved as [name] and [environment] in [projectId] and [repo] would be the same
     * set as [other], and so replace it. The same name under another repo, or in another project,
     * is a different set. [otherRepo] is the repo [other] sits under. GitHub sets are named by
     * their repo, so the name alone tells them apart. Two Firebase apps of one kind (two iOS
     * apps) are told apart by the name typed for each, [label]. A .env and a local.properties
     * of the same name and stage are two files, told apart by [format]; so are a local.properties
     * and a gradle.properties, told apart by [fileName].
     */
    fun sameSet(
        other: EnvFile, otherRepo: String, service: Service, serviceName: String,
        name: String, environment: String, projectId: String, repo: String, label: String = "", format: EnvFormat = EnvFormat.DOTENV, fileName: String = "",
    ): Boolean =
        (service != Service.ENV || (other.envFormat == format && EnvFormats.customName(other).equals(EnvFormats.customName(format, environment.trim(), fileName), true))) &&
        // A service typed under "Other" that the app knows by name is that service.
        Service.of(service.storedKind, service.storedService(serviceName)).let { s -> other.serviceKind == s && (s != Service.OTHER || other.service.trim().equals(serviceName.trim(), true)) } &&
            other.project.equals(name.trim(), true) && other.environment.equals(environment.trim(), true) &&
            other.projectId == projectId && (service != Service.FIREBASE || other.label.trim().equals(label.trim(), true)) &&
            (service == Service.GITHUB || projectId.isEmpty() || otherRepo.equals(repo, true))

    /** The environments a new set could go in, that [siblings] don't have yet. */
    fun missing(service: Service, siblings: List<EnvFile>): List<String> {
        val have = siblings.map { it.environment.lowercase() }.toSet()
        val usual = when (service) {
            Service.VERCEL -> listOf("production", "preview", "development")
            Service.GITHUB -> listOf(GITHUB_REPO_SCOPE, "production", "staging", "preview")
            Service.NETLIFY -> NETLIFY_CONTEXTS
            Service.CLOUDFLARE -> if (siblings.any { it.environment == "worker" }) emptyList() else listOf("production", "preview")
            else -> emptyList()
        }
        return usual.filter { it !in have }
    }

    /** What an environment is called on screen: "Production", "Preview · main", "Repository", "staging". */
    fun label(service: Service, environment: String): String = when (service) {
        Service.VERCEL -> vercelPlaceLabel(environment).ifEmpty { "Every environment" }
        Service.GITHUB -> if (environment.isBlank() || environment == GITHUB_REPO_SCOPE) "Repository" else environment
        Service.NETLIFY -> netlifyContextLabel(environment)
        else -> environment
    }

    /** Whether [set] is an older Vercel set that keeps every environment in one, told apart per value. */
    fun isMixedVercel(set: EnvFile): Boolean = set.serviceKind == Service.VERCEL && set.environment.isBlank()

    /**
     * An older all-in-one Vercel set as one set per environment. A value meant for several
     * environments goes into each; project settings (not secret) go into every one.
     * Environments with no values are left out.
     */
    fun splitVercel(set: EnvFile): List<EnvFile> {
        val settings = set.entries.filter { !it.secret }
        return VERCEL_TARGETS.mapNotNull { t ->
            val mine = set.entries.filter { it.secret && (it.targets.isEmpty() || t in it.targets) }
            if (mine.isEmpty()) null
            else set.copy(id = "", environment = t, entries = mine.map { it.copy(targets = listOf(t)) } + settings, createdAt = 0, updatedAt = 0)
        }
    }

    /** [entries] with [entry] put in: it replaces one with the same name, else goes at the end. */
    fun put(entries: List<EnvEntry>, entry: EnvEntry, oldKey: String? = null): List<EnvEntry> {
        val i = entries.indexOfFirst { it.key == (oldKey ?: entry.key) }
        if (i < 0) return entries.filter { it.key != entry.key } + entry
        return entries.mapIndexedNotNull { j, e -> when { j == i -> entry; e.key == entry.key -> null; else -> e } }
    }

    /**
     * The values of [set] that other environments of the same project hold too: each name with
     * the environments that have the same name and the same value, in order. A name is left out
     * when its value is empty or no other environment has it. Older all-in-one sets are skipped.
     */
    fun shared(set: EnvFile, all: List<EnvFile>): Map<String, List<String>> {
        if (set.environment.isBlank()) return emptyMap()
        val others = siblings(set, all).filter { it.id != set.id && it.environment.isNotBlank() && !it.environment.equals(set.environment, true) }
        if (others.isEmpty()) return emptyMap()
        return set.entries.filter { it.value.isNotEmpty() }.mapNotNull { e ->
            val same = others.filter { o -> o.entries.any { it.key == e.key && sameValueKey(it.value) == sameValueKey(e.value) } }.map { it.environment }
            if (same.isEmpty()) null else e.key to same
        }.toMap()
    }

    /** [entries] with the ones named in [shared] moved to the end, each group keeping its order. */
    fun sharedLast(entries: List<EnvEntry>, shared: Set<String>): List<EnvEntry> =
        if (shared.isEmpty()) entries else entries.filter { it.key !in shared } + entries.filter { it.key in shared }

    /** [shared] as the tag shown on each value: "Shared · Preview", "Shared · Preview, Development", "Shared · 3 environments". */
    fun sharedTags(set: EnvFile, all: List<EnvFile>): Map<String, String> {
        // A Firebase app goes by its own name ("Android app", or the one typed for it).
        val firebase = set.serviceKind == Service.FIREBASE
        val names = if (firebase) siblings(set, all).associate { it.environment to it.childLabel() } else emptyMap()
        return shared(set, all).mapValues { (_, envs) ->
            if (envs.size > 2) "Shared · ${envs.size} ${if (firebase) "apps" else "environments"}"
            else "Shared · " + envs.joinToString(", ") { names[it] ?: label(set.serviceKind, it) }
        }
    }

    /** The targets a value in [set] carries: a Vercel set's own environment, nothing for others. */
    fun targetsFor(set: EnvFile, secret: Boolean): List<String> =
        if (set.serviceKind == Service.VERCEL && secret && set.environment.isNotBlank()) listOf(vercelTarget(set.environment)) else emptyList()
}
