package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.appList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** How much a finding matters: wrong now, worth a look, or just so you know. */
enum class Level { ERROR, CHECK, INFO }

/** The parts of the checkup page. */
enum class CheckArea(val title: String) {
    ERRORS("Errors"), SYNC("Sync"), DIFFERENT("Same name, different values"), KEYSTORES("Keystores"),
    FIREBASE("Firebase apps"), GOOGLE("Google keys"), UNLINKED("Not in a project or repo"), SEPARATE("Kept apart"),
}

/** One thing the checkup found, and the item to open for it ([kind] null when there's none). */
data class Finding(
    val id: String, val level: Level, val area: CheckArea, val title: String, val detail: String,
    val kind: PlaceKind? = null, val itemId: String = "",
)

/**
 * Looks across the whole vault for values that are wrong, out of step, linked under other
 * names, or kept apart when they might belong together.
 */
object Checkup {
    private val GITHUB_NAME = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    private val json = Json { ignoreUnknownKeys = true }

    /** The environment a set's values are for, so values meant for the same place compare: production, preview or development. */
    fun stage(set: EnvFile): String? = when (set.serviceKind) {
        Service.VERCEL -> if (set.environment.isBlank()) null else vercelTarget(set.environment)
        Service.GITHUB -> if (set.environment == GITHUB_REPO_SCOPE || set.environment.isBlank()) "production" else stageOf(set.environment)?.label
        Service.ENV -> stageOf(set.environment)?.label
        else -> null
    }

    /** The Android package names a Firebase set holds: its google-services.json's apps. */
    fun androidPackages(f: EnvFile): List<String> =
        (f.entries.filter { !it.gone && it.key == "packageName" }.map { it.value } +
            f.entries.filter { !it.gone && it.key.startsWith(FirebaseConfig.APP_ID_PREFIX) }.map { it.key.removePrefix(FirebaseConfig.APP_ID_PREFIX) })
            .filter { it.isNotBlank() }.distinct()

    private fun place(s: EnvFile) = s.fullName() + s.scopeName().let { if (it.isBlank()) "" else " · $it" }

    fun run(
        sets: List<EnvFile>, apiKeys: List<ApiKeyItem>, keystores: List<KeystoreItem>,
        groups: List<LinkGroup> = ValueLinks.groups(sets, apiKeys, keystores),
        /** How a set stands against what its service held when last seen; null when it never looked. */
        changedThere: (EnvFile) -> Int = { 0 },
        syncs: (EnvFile) -> Boolean = { false },
        /** How many names of a set differ from what its service held when last seen. */
        differs: (EnvFile) -> Int = { 0 },
        /** Sets that have nothing to sync with (a deleted Vercel project's kept copy): no place for a value. */
        skip: Set<String> = emptySet(),
        /** The vault's projects, to tell an item tied to an app or repo from one only in the project. */
        projects: List<ProjectItem> = emptyList(),
        /** Why a set's service couldn't be reached on the last look, null when it could. */
        unreachable: (EnvFile) -> String? = { null },
    ): List<Finding> = buildList {
        // ---- errors ----
        sets.forEach { s ->
            s.entries.filter { it.key.isNotBlank() }.groupBy { it.key to it.targets }.filter { it.value.size > 1 }.keys.forEach { (k, _) ->
                add(Finding("dup:${s.id}:$k", Level.ERROR, CheckArea.ERRORS, "$k is in ${place(s)} twice", "Only one of them is used. Remove the other", PlaceKind.SET, s.id))
            }
            s.entries.filter { e ->
                e.secret && e.value.isNotEmpty() && e.value != e.value.trim() && !e.value.contains('\n')
            }.forEach { e ->
                add(Finding("space:${s.id}:${e.key}", Level.ERROR, CheckArea.ERRORS, "${e.key} starts or ends with a space", place(s) + ". Usually a copy slip", PlaceKind.SET, s.id))
            }
            if (s.serviceKind == Service.GITHUB) s.entries.filter { it.key.isNotBlank() && (!GITHUB_NAME.matches(it.key) || it.key.uppercase().startsWith("GITHUB_")) }.forEach { e ->
                add(Finding("ghname:${s.id}:${e.key}", Level.ERROR, CheckArea.ERRORS, "GitHub won't take the name ${e.key}",
                    "Letters, digits and _ only, not starting with GITHUB_", PlaceKind.SET, s.id))
            }
            // A keystore kept in the set whose password beside it doesn't open it.
            KeystoreSecrets.find(s.entries).forEach { k ->
                val ks = KeystoreSecrets.match(k, keystores) ?: return@forEach
                val pw = k.value(s.entries, k.storePasswordKey)
                if (k.storePasswordKey != null && pw.isNotEmpty() && pw != ks.storePassword) {
                    add(Finding("kspw:${s.id}:${k.fileKey}", Level.ERROR, CheckArea.ERRORS, "${k.storePasswordKey} doesn't open ${ks.name}",
                        "${place(s)} keeps the ${ks.name} file with a different store password", PlaceKind.SET, s.id))
                }
            }
        }

        // Two sets saved for one place: values drift apart between them.
        // A .env file is only a name, so the same name under another app or project is another file.
        sets.groupBy {
            listOf(it.kind, it.service.trim().lowercase(), (it.remoteId.ifBlank { it.project }).lowercase(), it.environment.lowercase(), it.label.trim().lowercase()) +
                // A .env, a local.properties and a gradle.properties of one app are three files, whatever stage each is for.
                if (it.serviceKind == Service.ENV) listOf(it.projectId, it.app.ifBlank { it.repo }.lowercase(), it.envFormat.id, EnvFormats.customName(it).lowercase()) else emptyList()
        }.values.filter { it.size > 1 }.forEach { same ->
            val s = same.first()
            add(Finding("twice:${s.id}", Level.CHECK, CheckArea.ERRORS, "${place(s)} is saved ${if (same.size == 2) "twice" else "${same.size} times"}",
                "Same place, ${same.size} configs with ${same.joinToString(" and ") { "${it.entries.size}" }} values. Keep one and delete the ${if (same.size == 2) "other" else "others"}", PlaceKind.SET, s.id))
        }

        // ---- sync ----
        sets.filter { it.id !in skip }.forEach { s ->
            val why = unreachable(s) ?: return@forEach
            add(Finding("reach:${s.id}", Level.ERROR, CheckArea.SYNC, "Couldn't reach ${if (s.serviceKind == Service.GITHUB) "GitHub" else "Vercel"} for ${place(s)}",
                "$why Check the name, or delete the config if it was a test", PlaceKind.SET, s.id))
        }
        sets.filter(syncs).forEach { s ->
            val changed = changedThere(s)
            val where = if (s.serviceKind == Service.GITHUB) "GitHub" else "Vercel"
            if (s.synced != null && changed > 0) add(Finding("chg:${s.id}", Level.CHECK, CheckArea.SYNC, "${place(s)} changed on $where", "$changed ${if (changed == 1) "value" else "values"} to pull or push", PlaceKind.SET, s.id))
            val empty = RemoteSync.emptyNames(s.entries) { true }
            if (empty.isNotEmpty()) add(Finding("empty:${s.id}", Level.CHECK, CheckArea.SYNC, "${empty.size} ${if (empty.size == 1) "name has" else "names have"} no value", place(s) + ": " + empty.take(4).joinToString(", "), PlaceKind.SET, s.id))
            // Never synced only matters when the two differ: a set that is the same as its service has nothing waiting.
            val apart = if (s.synced == null) differs(s) else 0
            if (apart > 0) add(Finding("never:${s.id}", Level.CHECK, CheckArea.SYNC, "${place(s)} isn't the same as $where",
                "$apart ${if (apart == 1) "name differs" else "names differ"}. Open it to sync", PlaceKind.SET, s.id))
        }

        // Empty names the vault already holds a value for, under the same name.
        Fill.targets(sets, sets).forEach { t ->
            val n = t.rows.size
            val from = t.rows.map { it.options.first().from }.distinct()
            add(Finding("fill:${t.set.id}", Level.CHECK, CheckArea.SYNC, "$n empty ${if (n == 1) "name" else "names"} in ${place(t.set)} can be filled",
                "The vault holds ${if (n == 1) "its value" else "their values"} in " + from.take(2).joinToString(", ") + (if (from.size > 2) " +${from.size - 2}" else "") + ". Open it to fill", PlaceKind.SET, t.set.id))
        }

        // Values a .env file holds that no place of its app does: to say where they go, or that they are local.
        val onlyHere = sets.filter { it.serviceKind == Service.ENV }.mapNotNull { OnlyHere.forFile(it, sets, skip) }
        onlyHere.forEach { t ->
            val n = t.rows.size
            add(Finding("only:${t.file.id}", Level.CHECK, CheckArea.SYNC,
                "$n ${if (n == 1) "value" else "values"} in ${place(t.file)} ${if (n == 1) "has" else "have"} no place yet",
                t.rows.take(3).joinToString(", ") { it.key } + (if (n > 3) " +${n - 3}" else "") + ". Open the file to say where ${if (n == 1) "it goes" else "they go"}, or keep ${if (n == 1) "it" else "them"} for this computer", PlaceKind.SET, t.file.id))
        }

        // ---- same name, different values, for the same environment ----
        // One app at a time: two apps of a project each have their own DATABASE_URL. A value kept for this computer may differ.
        sets.filter { it.projectId.isNotBlank() && stage(it) != null }.groupBy { Triple(it.projectId, it.app.ifBlank { it.repo }.lowercase(), stage(it)) }.forEach { (_, same) ->
            if (same.map { it.serviceKind }.distinct().size < 2) return@forEach
            val byKey = same.flatMap { s -> s.entries.filter { it.secret && it.value.isNotBlank() && !it.gone && !it.local }.map { Triple(it.key.uppercase(), it.value, s) } }.groupBy { it.first }
            byKey.forEach { (k, list) ->
                val values = list.map { sameValueKey(it.second) }.distinct()
                if (values.size > 1 && list.map { it.third.serviceKind }.distinct().size > 1) {
                    val first = list.first().third
                    add(Finding("diff:${first.projectId}:${stage(first)}:$k", Level.CHECK, CheckArea.DIFFERENT, "$k differs between ${list.size} places",
                        list.joinToString(" · ") { place(it.third) } + ". One may be out of date", PlaceKind.SET, first.id))
                }
            }
        }

        // ---- keystores: as a file and as base64 in sets ----
        val inSets = sets.flatMap { s -> KeystoreSecrets.find(s.entries).map { it to s } }
        inSets.forEach { (k, s) ->
            if (KeystoreSecrets.match(k, keystores) == null) add(Finding("ksnot:${s.id}:${k.fileKey}", Level.CHECK, CheckArea.KEYSTORES,
                "A keystore in ${place(s)} isn't saved as a keystore", "${k.fileKey} holds one. Save it to see its certificate and when it runs out", PlaceKind.SET, s.id))
        }
        // Names made for a keystore or a google-services.json that hold nothing yet.
        sets.forEach { s ->
            KeystoreSecrets.slots(s.entries).forEach { k ->
                add(Finding("ksunset:${s.id}:${k.fileKey}", Level.CHECK, CheckArea.KEYSTORES, "${k.fileKey} in ${place(s)} has no keystore yet",
                    "Fill it from a saved keystore on the config's page", PlaceKind.SET, s.id))
            }
            GoogleServicesSecrets.slots(s.entries).forEach { key ->
                add(Finding("gsunset:${s.id}:$key", Level.CHECK, CheckArea.FIREBASE, "$key in ${place(s)} has no file yet",
                    "Fill it from a Firebase Android config on the config's page", PlaceKind.SET, s.id))
            }
        }
        // A Firebase project with no service account key in any of its sets. The key is the project's own, kept on its Server set.
        sets.filter { it.serviceKind == Service.FIREBASE }
            .groupBy { s -> s.projectId to (s.entries.firstOrNull { it.key == "projectId" }?.value?.takeIf { it.isNotBlank() } ?: s.project).lowercase() }
            .forEach { (_, group) ->
                if (group.none { s -> s.entries.any { Inspect.value(it.value)?.kind == "Service account key" } }) {
                    val at = group.firstOrNull { it.environment == "admin" } ?: group.first()
                    add(Finding("fbnokey:${at.id}", Level.CHECK, CheckArea.FIREBASE, "${at.project} has no service account key yet",
                        "It is one key for the whole Firebase project. Paste it on the project's Server config", PlaceKind.SET, at.id))
                }
            }
        keystores.filter { it.signing == SigningKind.KEYSTORE }.forEach { ks ->
            val uses = inSets.filter { (k, _) -> KeystoreSecrets.match(k, listOf(ks)) != null }.map { it.second }
            if (uses.isEmpty()) add(Finding("ksalone:${ks.id}", Level.INFO, CheckArea.SEPARATE, "${ks.name} is only kept as a file",
                "No GitHub or Vercel config holds it as base64", PlaceKind.KEYSTORE, ks.id))
            else add(Finding("kslinked:${ks.id}", Level.INFO, CheckArea.KEYSTORES, "${ks.name} is in ${uses.size} ${if (uses.size == 1) "config" else "configs"} as base64",
                uses.joinToString(" · ") { place(it) }, PlaceKind.KEYSTORE, ks.id))
        }

        // ---- Firebase Android apps and the keystores that sign them ----
        // Google sign-in and App Check need the signing key's SHA-1 in Firebase; without the keystore saved, nothing can be compared.
        sets.filter { it.serviceKind == Service.FIREBASE && it.id !in skip }.forEach { f ->
            val packages = androidPackages(f)
            if (packages.isEmpty()) return@forEach
            val signed = f.projectId.isNotBlank() && keystores.any { it.projectId == f.projectId && it.signing == SigningKind.KEYSTORE }
            if (!signed) add(Finding("fbks:${f.id}", Level.CHECK, CheckArea.FIREBASE,
                "No keystore for ${packages.first()}" + if (packages.size > 1) " +${packages.size - 1}" else "",
                if (f.projectId.isBlank()) "${place(f)} has an Android app but isn't in a project, so no keystore can go with it. Link it, then save the keystore that signs the app"
                else "${place(f)} has an Android app, and its project has no keystore saved. Save the one that signs the app, to check its SHA-1 against Firebase",
                PlaceKind.SET, f.id))
        }

        // ---- not in a project, or in one but not tied to an app or repo ----
        fun project(id: String) = projects.firstOrNull { it.id == id }
        fun unlinked(id: String, name: String, projectId: String, app: String, repo: String, appMatters: Boolean, kind: PlaceKind) {
            if (projectId.isBlank()) {
                add(Finding("noproj:$id", Level.CHECK, CheckArea.UNLINKED, "$name isn't in a project", "Open it and choose its project", kind, id))
                return
            }
            val p = project(projectId) ?: run { add(Finding("noproj:$id", Level.CHECK, CheckArea.UNLINKED, "$name is in a project that's gone", "Open it and choose its project again", kind, id)); return }
            if (appMatters && app.isBlank() && repo.isBlank() && p.appList.size > 1) {
                add(Finding("noapp:$id", Level.CHECK, CheckArea.UNLINKED, "$name isn't tied to an app of ${p.name}",
                    "${p.name} has ${p.appList.size} apps. Open it and say which one it's for", kind, id))
            }
        }
        sets.filter { it.id !in skip }.forEach { s ->
            // GitHub and Vercel sets belong to their repo or Vercel project already; a .env file names only itself.
            unlinked(s.id, place(s), s.projectId, s.app, s.repo, appMatters = s.serviceKind == Service.ENV, kind = PlaceKind.SET)
        }
        apiKeys.forEach { a -> unlinked(a.id, a.title.ifBlank { "An API key" }, a.projectId, a.app, a.repo, appMatters = true, kind = PlaceKind.API_KEY) }
        keystores.forEach { k -> unlinked(k.id, k.name, k.projectId, k.app, k.repo, appMatters = true, kind = PlaceKind.KEYSTORE) }

        // ---- Google keys and the Firebase projects they belong to ----
        val firebase = sets.filter { it.serviceKind == Service.FIREBASE }
        fun firebaseFor(projectId: String) = firebase.firstOrNull { f -> f.project.equals(projectId, true) || f.entries.any { it.key == "projectId" && it.value.equals(projectId, true) } }
        val googleSeen = mutableSetOf<String>()
        fun google(value: String, name: String, where: String, kind: PlaceKind, id: String) {
            val (key, what) = ValueLinks.canonical(value) ?: return
            if (!key.startsWith("json:") || what == "JSON") return
            val o = runCatching { json.parseToJsonElement(key.removePrefix("json:")) as? JsonObject }.getOrNull() ?: return
            val pid = (o["project_id"] as? JsonPrimitive)?.contentOrNull ?: ((o["project_info"] as? JsonObject)?.get("project_id") as? JsonPrimitive)?.contentOrNull ?: return
            if (!googleSeen.add("$pid:$name:$id")) return
            val fb = firebaseFor(pid)
            if (fb == null) add(Finding("gnot:$id:$name", Level.CHECK, CheckArea.GOOGLE, "$what for $pid has no Firebase config",
                "$name in $where. Add the Firebase project to keep its config beside it", kind, id))
            else if (fb.id != id) add(Finding("glink:$id:$name", Level.INFO, CheckArea.GOOGLE, "$what for $pid", "$name in $where · goes with ${place(fb)}", kind, id))
        }
        sets.forEach { s -> s.entries.forEach { e -> google(e.value, e.key, place(s), PlaceKind.SET, s.id) } }
        apiKeys.forEach { a -> google(a.key, a.title, "API keys", PlaceKind.API_KEY, a.id); google(a.secret, a.title, "API keys", PlaceKind.API_KEY, a.id) }

        // ---- kept apart ----
        val linked = groups.flatMap { g -> g.places.filter { it.kind == PlaceKind.SET }.map { it.itemId to it.name } }.toSet()
        // A build file (local.properties, an .xcconfig) is for a computer by its nature: nothing to say about it.
        sets.filter { it.serviceKind == Service.ENV && !it.isBuildFile && it.projectId.isNotBlank() }.forEach { s ->
            val hasService = sets.any { it.projectId == s.projectId && it.serviceKind != Service.ENV && it.id != s.id }
            // Said above, with something to do about it, when the file has a hosting place to compare with.
            if (!hasService || onlyHere.any { it.file.id == s.id }) return@forEach
            val alone = s.entries.filter { it.secret && !it.local && it.only.isEmpty() && it.value.length >= 8 && (s.id to it.key) !in linked }.map { it.key }
            if (alone.isNotEmpty()) add(Finding("alone:${s.id}", Level.INFO, CheckArea.SEPARATE, "${alone.size} only in ${place(s)}",
                alone.take(5).joinToString(", ") + ". Not on GitHub or Vercel; fine if they're only for this computer", PlaceKind.SET, s.id))
        }
    }
}
