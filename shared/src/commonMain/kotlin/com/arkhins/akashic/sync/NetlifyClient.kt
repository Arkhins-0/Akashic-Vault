package com.arkhins.akashic.sync

import com.arkhins.akashic.dev.NETLIFY_CONTEXTS
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.Vault
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

class NetlifyException(val status: Int, message: String) : Exception(message)

/**
 * A Netlify site: where it is served, the team that owns it, and the repo and branch it builds.
 * [repo] is owner/name, blank for a site that isn't built from a repo.
 */
data class NetlifySite(
    val id: String, val name: String, val url: String, val customDomain: String,
    val accountId: String, val accountName: String, val repo: String, val branch: String, val updatedAt: String,
)

/**
 * One value of a variable. [context] is all, production, deploy-preview, branch-deploy, dev or
 * branch; a branch value names its branch in [branch]. [value] is null when Netlify keeps it back
 * (a secret, outside local development).
 */
data class NetlifyValue(val context: String, val branch: String, val value: String?)

/** A site's environment variable with its value for each deploy context. */
data class NetlifyVar(val key: String, val secret: Boolean, val scopes: List<String>, val values: List<NetlifyValue>)

/**
 * Netlify's API for what the app reads: whose token it is, the sites it reaches, and a site's
 * environment variables. Nothing is written to Netlify.
 */
class NetlifyClient(private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Whose token it is: the person's name, else the email. */
    suspend fun me(token: String): String {
        val o = obj(api(token, "/user"))
        return o?.str("full_name") ?: o?.str("email") ?: ""
    }

    /** Every site the token reaches, by name. */
    suspend fun sites(token: String): List<NetlifySite> {
        val out = mutableListOf<NetlifySite>()
        for (page in 1..10) {
            val items = arr(api(token, "/sites?filter=all&per_page=$PER_PAGE&page=$page"))
            out += items.mapNotNull(::siteOf)
            if (items.size < PER_PAGE) break
        }
        return out.distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }

    suspend fun site(token: String, id: String): NetlifySite? = obj(api(token, "/sites/${enc(id)}"))?.let(::siteOf)

    /** The site's environment variables, by name. */
    suspend fun env(token: String, accountId: String, siteId: String): List<NetlifyVar> =
        arr(api(token, "/accounts/${enc(accountId)}/env?site_id=${enc(siteId)}")).mapNotNull { o ->
            val key = o.str("key") ?: return@mapNotNull null
            val secret = (o["is_secret"] as? JsonPrimitive)?.booleanOrNull == true
            val values = (o["values"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { v ->
                val text = (v["value"] as? JsonPrimitive)?.contentOrNull
                // A secret comes back empty or masked outside local development: it is told apart from a value that is really empty.
                NetlifyValue(v.str("context") ?: "all", v.str("context_parameter").orEmpty(), if (secret && (text.isNullOrEmpty() || text.all { it == '*' })) null else text.orEmpty())
            }
            NetlifyVar(key, secret, (o["scopes"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, values)
        }.sortedBy { it.key }

    private fun siteOf(o: JsonObject): NetlifySite? {
        val id = o.str("id") ?: return null
        val build = o["build_settings"] as? JsonObject
        return NetlifySite(
            id, o.str("name") ?: id, o.str("ssl_url") ?: o.str("url").orEmpty(), o.str("custom_domain").orEmpty(),
            o.str("account_id").orEmpty(), o.str("account_name") ?: o.str("account_slug").orEmpty(),
            build?.str("repo_path").orEmpty(), build?.str("repo_branch").orEmpty(), o.str("updated_at").orEmpty(),
        )
    }

    private suspend fun api(token: String, path: String): String {
        val r = try {
            http.request("GET", API + path, null, mapOf("Authorization" to "Bearer $token", "User-Agent" to GitHubClient.USER_AGENT), "application/json")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            throw NetlifyException(0, "No connection to Netlify. Check the internet and try again.")
        }
        if (r.status in 200..299) return r.body
        val message = obj(r.body)?.str("message")
        throw NetlifyException(r.status, when (r.status) {
            401 -> "Netlify doesn't accept this token. It may have run out or been deleted."
            403 -> "This token isn't allowed to read this."
            404 -> "Netlify doesn't know this one."
            429 -> "Netlify asks to slow down. Try again in a minute."
            else -> message ?: "Netlify answered with an error (${r.status})."
        })
    }

    private fun obj(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
    private fun arr(text: String): List<JsonObject> = (runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    companion object {
        const val API = "https://api.netlify.com/api/v1"
        /** Where a personal access token is made. */
        const val NEW_TOKEN_URL = "https://app.netlify.com/user/applications#personal-access-tokens"
        private const val PER_PAGE = 100

        private fun enc(s: String) = NeonClient.enc(s)
        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
    }
}

/** A site's variables laid out the way the vault keeps them: one set for each deploy context. */
object NetlifyEnv {
    /** The name the site's ID is kept under, as the Netlify CLI and build plugins read it. */
    const val SITE_ID = "NETLIFY_SITE_ID"

    /** The contexts to offer: Netlify's four, the preview server when the site sets a value for it, then each branch that has a value of its own. */
    fun contexts(vars: List<NetlifyVar>): List<String> =
        NETLIFY_CONTEXTS + listOfNotNull("dev-server".takeIf { c -> vars.any { v -> v.values.any { it.context == c } } }) + vars.flatMap { v -> v.values.filter { it.context == "branch" && it.branch.isNotBlank() }.map { "branch:" + it.branch } }.distinct().sorted()

    /**
     * What a deploy in [context] gets: for each variable the value set for that context, else the
     * one set for every context. A branch falls back to the branch-deploy value first. A variable
     * with no value there is left out; a secret Netlify keeps back goes in by name, empty.
     */
    fun entries(vars: List<NetlifyVar>, context: String): List<EnvEntry> = vars.mapNotNull { v ->
        fun of(c: String) = v.values.firstOrNull { it.context == c }
        val hit = if (context.startsWith("branch:")) {
            v.values.firstOrNull { it.context == "branch" && it.branch == context.removePrefix("branch:") } ?: of("branch-deploy")
        } else if (context == "dev-server") of(context) ?: of("dev") // the preview server takes local development's values unless it has its own
        else of(context)
        val value = hit ?: of("all") ?: return@mapNotNull null
        EnvEntry(v.key, value.value.orEmpty(), secret = true)
    }

    /** The set for one context: the variables, and the site's ID as a setting. */
    fun set(site: NetlifySite, vars: List<NetlifyVar>, context: String): List<EnvEntry> =
        entries(vars, context) + EnvEntry(SITE_ID, site.id, secret = false)

    /** How many of [vars] hold a value Netlify won't show in [context]. */
    fun hidden(vars: List<NetlifyVar>, context: String): Int = entries(vars, context).count { it.value.isEmpty() }
}

/** The optional Netlify connection: read sites and their environment variables with a personal access token. */
class NetlifyAccount(vault: Vault, http: Http?) : KeyAccount(vault, Vault.NETLIFY_FILE, http != null) {
    val client: NetlifyClient? = if (http != null) NetlifyClient(http) else null

    /** The sites read last, so a page opened again shows them at once. */
    var sites: List<NetlifySite>? = null

    /** Signs in with a personal access token; Netlify is asked whose it is before it's kept. */
    suspend fun signIn(raw: String): SignInResult {
        val c = client ?: return SignInResult.Failed("Netlify isn't available here.")
        val token = GitHubCli.clean(raw) ?: return SignInResult.Failed("That doesn't look like a Netlify token.")
        val name = try { c.me(token) } catch (e: NetlifyException) { return SignInResult.Failed(e.message ?: "") }
        keep(token, name.ifBlank { "Netlify" }, "", "")
        return SignInResult.Done(name.ifBlank { "Netlify" })
    }

    override fun cleared() { sites = null }
}
