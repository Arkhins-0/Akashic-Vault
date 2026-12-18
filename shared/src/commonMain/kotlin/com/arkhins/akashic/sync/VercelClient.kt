package com.arkhins.akashic.sync

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

class VercelException(val status: Int, message: String) : Exception(message)

data class VercelUser(val username: String, val name: String)

data class VercelTeam(val id: String, val slug: String, val name: String)

/** A deployment's state as Vercel names it: READY, BUILDING, ERROR, QUEUED, INITIALIZING, CANCELED, BLOCKED or DELETED. */
data class VercelDeployment(
    val id: String,
    val url: String,
    val createdAt: Long,
    val state: String,
    /** "production", "staging", or blank for a preview. */
    val target: String,
    val branch: String,
    val commitMessage: String,
    val sha: String,
    val inspectorUrl: String,
    val errorMessage: String,
) {
    val production: Boolean get() = target == "production"
    val status: DeployStatus get() = DeployStatus.of(state)
}

/** The few states a person cares about. */
enum class DeployStatus {
    READY, BUILDING, ERROR, STOPPED;

    companion object {
        fun of(state: String): DeployStatus = when (state.uppercase()) {
            "READY" -> READY
            "BUILDING", "QUEUED", "INITIALIZING" -> BUILDING
            "ERROR" -> ERROR
            else -> STOPPED
        }
    }
}

data class VercelProject(
    val id: String,
    val name: String,
    val framework: String,
    val updatedAt: Long,
    /** owner/name of the linked GitHub repo; blank when none. */
    val repo: String,
    val productionBranch: String,
    /** The newest deployments Vercel lists with the project, newest first. */
    val latest: List<VercelDeployment>,
) {
    /** The newest production deployment, or else the newest one. */
    val current: VercelDeployment? get() = latest.filter { it.production }.maxByOrNull { it.createdAt } ?: latest.maxByOrNull { it.createdAt }
}

data class VercelDomain(val name: String, val verified: Boolean, val redirect: String, val gitBranch: String)

/** Whether a domain points at Vercel, and the record to add when it doesn't. */
data class DomainCheck(val misconfigured: Boolean, val configuredBy: String, val cname: String, val ipv4: String)

/**
 * Vercel's REST API for what the app reads: the user, their teams, projects, each project's
 * domains and their DNS state, and deployments. Read only: nothing on Vercel is changed.
 */
class VercelClient(private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun user(token: String): VercelUser {
        val o = obj(api(token, "/v2/user"))?.get("user") as? JsonObject ?: throw VercelException(0, "Vercel sent an answer the app can't read.")
        return VercelUser(o.str("username"), o.str("name"))
    }

    suspend fun teams(token: String): List<VercelTeam> {
        val o = obj(api(token, "/v2/teams?limit=100")) ?: return emptyList()
        return (o["teams"] as? JsonArray).orEmpty().mapNotNull { e ->
            val t = e as? JsonObject ?: return@mapNotNull null
            VercelTeam(t.str("id").ifBlank { return@mapNotNull null }, t.str("slug"), t.str("name").ifBlank { t.str("slug") })
        }
    }

    /** Up to 100 projects, most recently updated first. */
    suspend fun projects(token: String, teamId: String?): List<VercelProject> {
        val el = parse(api(token, "/v10/projects?limit=$PAGE" + team(teamId)))
        // Documented both as a bare list and as { projects: [...] }.
        val arr = (el as? JsonArray) ?: ((el as? JsonObject)?.get("projects") as? JsonArray) ?: return emptyList()
        return arr.mapNotNull { e ->
            val p = e as? JsonObject ?: return@mapNotNull null
            val link = p["link"] as? JsonObject
            val repo = if (link != null && link.str("org").isNotBlank() && link.str("repo").isNotBlank()) link.str("org") + "/" + link.str("repo") else ""
            VercelProject(
                p.str("id").ifBlank { return@mapNotNull null }, p.str("name"), p.str("framework"), p.long("updatedAt"),
                repo, link?.str("productionBranch").orEmpty(),
                (p["latestDeployments"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::deployment) },
            )
        }.sortedByDescending { it.updatedAt }
    }

    suspend fun domains(token: String, projectId: String, teamId: String?): List<VercelDomain> {
        val o = obj(api(token, "/v9/projects/" + enc(projectId) + "/domains?limit=100" + team(teamId))) ?: return emptyList()
        return (o["domains"] as? JsonArray).orEmpty().mapNotNull { e ->
            val d = e as? JsonObject ?: return@mapNotNull null
            VercelDomain(d.str("name").ifBlank { return@mapNotNull null }, d.bool("verified"), d.str("redirect"), d.str("gitBranch"))
        }
    }

    suspend fun domainCheck(token: String, domain: String, teamId: String?): DomainCheck {
        val o = obj(api(token, "/v6/domains/" + enc(domain) + "/config" + team(teamId).replaceFirst('&', '?'))) ?: throw VercelException(0, "Vercel sent an answer the app can't read.")
        // rank 1 is Vercel's preferred value.
        fun best(key: String): String = (o[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .sortedBy { it.long("rank") }.firstOrNull()?.get("value")?.let { v ->
                when (v) {
                    is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.firstOrNull()
                    is JsonPrimitive -> v.contentOrNull
                    else -> null
                }
            }.orEmpty()
        return DomainCheck(o.bool("misconfigured"), o.str("configuredBy"), best("recommendedCNAME"), best("recommendedIPv4"))
    }

    /** The project's newest deployments, up to [limit]. */
    suspend fun deployments(token: String, projectId: String, teamId: String?, limit: Int = 40): List<VercelDeployment> {
        val o = obj(api(token, "/v7/deployments?projectId=" + enc(projectId) + "&limit=$limit" + team(teamId))) ?: return emptyList()
        return (o["deployments"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::deployment) }.sortedByDescending { it.createdAt }
    }

    private fun deployment(d: JsonObject): VercelDeployment? {
        val meta = d["meta"] as? JsonObject
        val git = d["gitSource"] as? JsonObject
        return VercelDeployment(
            id = d.str("uid").ifBlank { d.str("id") }.ifBlank { return null },
            url = d.str("url"),
            createdAt = d.long("createdAt").takeIf { it > 0 } ?: d.long("created"),
            state = d.str("readyState").ifBlank { d.str("state") },
            target = d.str("target"),
            branch = meta?.str("githubCommitRef").orEmpty().ifBlank { git?.str("ref").orEmpty() },
            commitMessage = meta?.str("githubCommitMessage").orEmpty(),
            sha = meta?.str("githubCommitSha").orEmpty().ifBlank { git?.str("sha").orEmpty() },
            inspectorUrl = d.str("inspectorUrl"),
            errorMessage = d.str("errorMessage"),
        )
    }

    private fun team(teamId: String?) = if (teamId.isNullOrBlank()) "" else "&teamId=" + enc(teamId)
    private fun onlyTeam(teamId: String?) = if (teamId.isNullOrBlank()) "" else "?teamId=" + enc(teamId)

    /**
     * A project's environment variables, values decrypted where Vercel allows. Sensitive ones come
     * without a value. [project] is the project's id or name.
     *
     * Vercel's list no longer decrypts (it answers decrypted: false even with decrypt=true), so an
     * encrypted value that comes back still locked is asked for on its own, which Vercel does decrypt.
     */
    suspend fun envs(token: String, project: String, teamId: String?): List<VercelEnv> {
        val e = parse(api(token, "/v10/projects/${enc(project)}/env?decrypt=true" + team(teamId)))
        val list = when (e) { is JsonArray -> e; is JsonObject -> e["envs"] as? JsonArray; else -> null }.orEmpty()
        val listed = envList(list)
        // Each locked value is its own request: a few at a time, each tried again when Vercel is busy,
        // and one read before and not changed since isn't asked for again.
        val gate = Semaphore(6)
        return coroutineScope {
            listed.map { v ->
                async {
                    if (v.value != null || v.sensitive || v.type == "plain" || v.id.isBlank()) return@async v
                    val mark = "$project/${v.id}/${v.updatedAt}"
                    guard.withLock { opened[mark] }?.let { return@async v.copy(value = it) }
                    gate.withPermit { decrypted(token, project, teamId, v.id) }?.let { value ->
                        guard.withLock { opened[mark] = value }
                        v.copy(value = value)
                    } ?: v
                }
            }.awaitAll()
        }
    }

    /** Values read one by one, by project, variable and when it last changed: kept in memory only, cleared by [forget]. */
    private var opened = HashMap<String, String>()
    private val guard = Mutex()

    /** Drops the values kept in memory (the vault locked). */
    fun forget() { opened = HashMap() }

    /** One variable's value, decrypted; null when Vercel won't give it. Tried up to three times when Vercel is busy or slow. */
    private suspend fun decrypted(token: String, project: String, teamId: String?, id: String): String? {
        repeat(3) { round ->
            try {
                return obj(api(token, "/v1/projects/${enc(project)}/env/${enc(id)}" + onlyTeam(teamId)))
                    ?.takeIf { it.bool("decrypted") }?.str("value")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: VercelException) {
                if (e.status != 429 && e.status != 0 && e.status < 500) return null
                delay(700L * (round + 1))
            }
        }
        return null
    }

    /**
     * Builds the project again from one of its deployments, so changed environment variables take
     * effect (POST /v13/deployments with the deployment's id). [production] sends it to Production;
     * otherwise it stays a preview. Returns the new deployment.
     */
    suspend fun redeploy(token: String, projectName: String, teamId: String?, deploymentId: String, production: Boolean): VercelDeployment? {
        val body = buildJsonObject {
            put("name", projectName); put("deploymentId", deploymentId)
            if (production) put("target", "production")
        }
        return obj(api(token, "/v13/deployments?forceNew=1" + team(teamId), "POST", body.toString()))?.let(::deployment)
    }

    private fun envList(list: List<kotlinx.serialization.json.JsonElement>): List<VercelEnv> {
        return list.mapNotNull { it as? JsonObject }.mapNotNull { o ->
            val key = o.str("key").ifBlank { return@mapNotNull null }
            val type = o.str("type")
            val targets = when (val t = o["target"]) {
                is JsonArray -> t.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                is JsonPrimitive -> listOfNotNull(t.contentOrNull)
                else -> emptyList()
            }
            val hidden = type == "sensitive" || type == "secret" || (type != "plain" && o["decrypted"] != null && !o.bool("decrypted"))
            val custom = (o["customEnvironmentIds"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            VercelEnv(o.str("id"), key, if (hidden) null else o.str("value"), type, targets, o.str("gitBranch"), o.long("updatedAt"), custom)
        }
    }

    /**
     * A project's custom environments, the ones beyond Production, Preview and Development, as
     * ID to name (GET /v9/projects/{id}/custom-environments). Empty on a plan without them.
     */
    suspend fun customEnvironments(token: String, project: String, teamId: String?): List<Pair<String, String>> =
        (obj(api(token, "/v9/projects/${enc(project)}/custom-environments" + onlyTeam(teamId)))?.get("environments") as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .mapNotNull { o -> o.str("id").takeIf { it.isNotEmpty() }?.let { it to o.str("slug").ifBlank { it } } }

    /** The names of the team's shared variables linked to [projectId] (GET /v1/env). A personal account has none. */
    suspend fun sharedEnvNames(token: String, teamId: String?, projectId: String): List<String> {
        if (teamId.isNullOrBlank()) return emptyList()
        val o = obj(api(token, "/v1/env?projectId=" + enc(projectId) + team(teamId))) ?: return emptyList()
        return (o["data"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("key")?.takeIf { k -> k.isNotBlank() } }.distinct()
    }

    /** Adds a variable to one environment (and one preview branch, when [gitBranch] is set). */
    suspend fun addEnv(token: String, project: String, teamId: String?, key: String, value: String, sensitive: Boolean, target: String, gitBranch: String = "") {
        val body = buildJsonObject {
            put("key", key); put("value", value); put("type", if (sensitive) "sensitive" else "encrypted")
            put("target", JsonArray(listOf(JsonPrimitive(target))))
            if (gitBranch.isNotBlank()) put("gitBranch", gitBranch)
        }
        val r = api(token, "/v10/projects/${enc(project)}/env" + onlyTeam(teamId), "POST", body.toString())
        val failed = (obj(r)?.get("failed") as? JsonArray).orEmpty().firstOrNull() as? JsonObject
        failed?.let { f -> throw VercelException(400, ((f["error"] as? JsonObject)?.str("message")).orEmpty().ifBlank { "Vercel didn't add $key." }) }
    }

    /** Changes a variable's value, or the environments it is used in. */
    suspend fun editEnv(token: String, project: String, teamId: String?, id: String, value: String? = null, targets: List<String>? = null) {
        val body = buildJsonObject {
            value?.let { put("value", it) }
            targets?.let { put("target", JsonArray(it.map(::JsonPrimitive))) }
        }
        api(token, "/v9/projects/${enc(project)}/env/${enc(id)}" + onlyTeam(teamId), "PATCH", body.toString())
    }

    suspend fun removeEnv(token: String, project: String, teamId: String?, id: String) {
        api(token, "/v9/projects/${enc(project)}/env/${enc(id)}" + onlyTeam(teamId), "DELETE", null)
    }

    /**
     * The account's tokens by name (GET /v6/user/tokens). Vercel gives the list only to a Full
     * Account token; any other gets a 403. Revoked ones are left out.
     */
    suspend fun tokens(token: String): List<TokenName> {
        val out = mutableListOf<TokenName>()
        var until: String? = null
        for (page in 1..5) {
            val o = obj(api(token, "/v6/user/tokens" + (until?.let { "?until=$it" } ?: ""))) ?: break
            for (t in (o["tokens"] as? JsonArray).orEmpty()) {
                val j = t as? JsonObject ?: continue
                if (j.long("revokedAt") > 0 || j.str("id").isEmpty()) continue
                out += TokenName("Vercel", j.str("id"), j.str("name"), createdAt = j.long("createdAt"), usedAt = j.long("activeAt"), expiresAt = j.long("expiresAt"))
            }
            until = ((o["pagination"] as? JsonObject)?.get("next") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" } ?: break
        }
        return out
    }

    private suspend fun api(token: String, path: String, method: String = "GET", body: String? = null): String {
        val headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/json", "User-Agent" to GitHubClient.USER_AGENT)
        val r = try { http.request(method, API + path, body, headers, "application/json") } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // leaving the page or reloading isn't a lost connection
        } catch (e: Exception) {
            throw VercelException(0, requestFailed("Vercel", e))
        }
        if (r.status in 200..299) return r.body
        val message = ((obj(r.body)?.get("error") as? JsonObject)?.str("message")).orEmpty().ifBlank { null }
        throw VercelException(r.status, httpFail("Vercel", r.status, message, when (r.status) {
            401 -> "The token expired or was revoked. Sign out and sign in again"
            403 -> "The token isn't allowed to do this, or doesn't reach this team"
            404 -> "This project, team or variable doesn't exist on Vercel, or the token can't see it"
            429 -> "Too many requests in a short time. Wait a minute"
            else -> null
        }))
    }

    private fun parse(text: String): JsonElement? = runCatching { json.parseToJsonElement(text) }.getOrNull()
    private fun obj(text: String): JsonObject? = parse(text) as? JsonObject

    companion object {
        const val API = "https://api.vercel.com"
        /** How many projects one read asks for. */
        const val PAGE = 100
        /** Vercel's page for a new access token. */
        const val NEW_TOKEN_URL = "https://vercel.com/account/settings/tokens"

        private fun enc(s: String) = buildString {
            s.encodeToByteArray().forEach { b ->
                val c = b.toInt() and 0xFF
                if (c.toChar().isLetterOrDigit() && c < 128 || c.toChar() in "-_.~") append(c.toChar()) else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        private fun JsonObject.long(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
        private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull == true
    }
}

/** One environment variable on Vercel. [value] is null when Vercel keeps it hidden. */
data class VercelEnv(
    val id: String,
    val key: String,
    val value: String?,
    val type: String,
    val targets: List<String>,
    val gitBranch: String,
    val updatedAt: Long,
    /** The custom environments it is used in, by ID. They are not among [targets]. */
    val custom: List<String> = emptyList(),
) {
    val sensitive: Boolean get() = type == "sensitive" || type == "secret"

    /** True when it is used in [target] (and, for a branch set, on that preview branch). */
    fun usedIn(target: String, branch: String): Boolean = target in targets && gitBranch.equals(branch, ignoreCase = true)

    fun remote() = com.arkhins.akashic.vault.RemoteValue(key, value, id, sensitive, targets, if (updatedAt > 0) updatedAt.toString() else "", plain = type == "plain")
}
