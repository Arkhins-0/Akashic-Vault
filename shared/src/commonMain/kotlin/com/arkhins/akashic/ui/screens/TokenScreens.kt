package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.TokenName
import com.arkhins.akashic.sync.CloudflareException
import com.arkhins.akashic.sync.CloudflareTokens
import com.arkhins.akashic.sync.cfPart
import com.arkhins.akashic.dev.known
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.rounded.Event
import com.arkhins.akashic.ui.AlertKind
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint

/** The services that let an app list an account's tokens. GitHub, Supabase and Netlify don't. */
internal val TOKEN_SERVICES = listOf("Vercel", "Cloudflare", "Neon")

/**
 * Reads the token lists of the services signed in to, and says when a new one appears. The
 * names stay in memory; the settings keep only ids, to know which were already seen.
 */
class TokenWatch(private val state: AppState, private val every: Long = 15 * 60_000L) {
    /** What each service listed last. A service not signed in to has no entry. */
    val lists = mutableStateMapOf<String, List<TokenName>>()
    /** Why a service's list couldn't be read, in its own words. */
    val errors = mutableStateMapOf<String, String>()
    private var at = 0L
    private var running = false

    suspend fun check(force: Boolean = false) {
        if (running || (!force && nowMillis() - at < every)) return
        running = true
        try {
            at = nowMillis()
            read("Vercel") {
                state.vercel.load()
                val t = state.vercel.token(); val c = state.vercel.client
                if (t == null || c == null) null else c.tokens(t)
            }
            // The marker differs from the first one, so the account's tokens now listed too don't all count as new.
            read("Cloudflare", "*2") {
                state.cloudflare.load()
                val keys = state.cloudflare.tokens(); val c = state.cloudflare.client
                if (keys.isEmpty() || c == null) null else {
                    var let = false
                    // Every account signed in is asked. One whose key stopped working doesn't hide the others' lists.
                    val all = keys.flatMap { t ->
                        try {
                            // A person's own tokens and each account's are two lists, and a token may be let into only one.
                            val mine = cfPart { c.tokens(t) }
                            val theirs = cfPart { c.accounts(t) }.orEmpty().map { a -> cfPart { c.accountTokens(t, a.id) } }
                            if (mine != null || theirs.any { it != null }) let = true
                            mine.orEmpty() + theirs.filterNotNull().flatten()
                        } catch (e: CloudflareException) { if (keys.size == 1) throw e else emptyList() }
                    }
                    if (!let) throw CloudflareException(403, "The token isn't allowed to read this")
                    all.distinctBy { it.id }
                }
            }
            read("Neon") {
                state.neon.load()
                val t = state.neon.token(); val c = state.neon.client
                if (t == null || c == null) null else c.apiKeys(t)
            }
        } finally { running = false }
    }

    private suspend fun read(service: String, seed: String = "*", get: suspend () -> List<TokenName>?) {
        val list = try { get() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            lists.remove(service); errors[service] = e.message ?: "The list couldn't be read"; return
        }
        errors.remove(service)
        if (list == null) { lists.remove(service); return }
        lists[service] = list
        val known = state.settings.state.value.knownTokens.toSet()
        val ids = list.map { "$service:${it.id}" }
        val seeded = "$service:$seed" in known
        val fresh = list.filter { "$service:${it.id}" !in known }
        // The first look only remembers what is there; after it, a name not seen before is new.
        if (seeded) for (t in fresh) state.alert(AlertKind.TOKEN_NEW, "New token on $service", t.name.ifBlank { "It has no name" }, "tokens")
        if (!seeded || fresh.isNotEmpty() || known.count { it.startsWith("$service:") } != ids.size + 1)
            state.settings.update { s -> s.copy(knownTokens = (s.knownTokens.filterNot { it.startsWith("$service:") } + "$service:$seed" + ids).distinct()) }
    }
}

/** "made 3 days ago · used today": a token's dates in one line. */
internal fun tokenLine(t: TokenName, now: Long = nowMillis()): String = listOfNotNull(
    "the account's".takeIf { t.owner.isNotBlank() },
    t.note.takeIf { it.isNotBlank() && it != "active" },
    when { t.createdAt > 0 -> "made ${ago(t.createdAt, now)}"; t.created.isNotBlank() -> "made ${t.created.take(10)}"; else -> null },
    when { t.usedAt > 0 -> "used ${ago(t.usedAt, now)}"; t.used.isNotBlank() -> "used ${t.used.take(10)}"; else -> "never used" },
    when { t.expiresAt in 1 until now -> "expired"; t.expires.isNotBlank() -> "ends ${t.expires.take(10)}"; else -> null },
).joinToString(" · ")

/** Why a list can't be read, with what would let it. */
internal fun tokenHint(service: String, error: String): String = when {
    service == "Vercel" && ("refused" in error || "403" in error) -> "Vercel lists tokens only for a Full Account token. The one signed in here is narrower. $error"
    service == "Cloudflare" && "allowed" in error -> "The token signed in here needs API Tokens Read to list your tokens, or Account API Tokens Read to list the account's. $error"
    else -> error
}

/** The tokens each signed-in service lists: names and dates only. */
@Composable
fun TokensScreen(state: AppState) {
    val watch = state.tokens
    var loading by remember { mutableStateOf(true) }
    var round by remember { mutableStateOf(0) }
    LaunchedEffect(round) { loading = true; watch.check(force = true); loading = false }
    // Cloudflare says how each token starts and ends, which is enough to know the kept ones by.
    val keys by state.vault.apiKeys.collectAsState()
    val kept = remember(keys) { keys.filter { it.known()?.service == "Cloudflare" } }

    Page {
        PageTop({ state.pop() }, "Settings", "Tokens on your services", null, Tint.API, Icons.Rounded.Key)
        SoftNote("Names and dates only, as each service lists them. A token made after today shows as an alert.", Tint.API, Icons.Rounded.Info)
        for (service in TOKEN_SERVICES) {
            val list = watch.lists[service]
            val error = watch.errors[service]
            if (list == null && error == null) continue
            Section(if (list == null) service else "$service · ${list.size}", trailing = { SectionAction(Icons.Rounded.Refresh, "Check again", Tint.API) { round++ } })
            Group {
                when {
                    list == null -> row { LinkRow(Icons.Rounded.WarningAmber, Tint.NEUTRAL, "Can't list its tokens", tokenHint(service, error.orEmpty())) }
                    list.isEmpty() -> row { LinkRow(Icons.Rounded.Key, Tint.NEUTRAL, "No tokens") }
                    else -> {
                        // The ones kept here come first.
                        list.sortedByDescending { t -> kept.any { t.fits(it.key) } }.forEach { t ->
                            val mine = kept.firstOrNull { t.fits(it.key) }
                            row { LinkRow(Icons.Rounded.Key, if (mine != null) Tint.API else Tint.NEUTRAL, t.name.ifBlank { "No name" }, listOfNotNull(mine?.let { "Kept as ${it.title}" }, tokenLine(t)).joinToString(" · ")) }
                        }
                        // Kept tokens whose end here isn't the one the service has.
                        val late = list.mapNotNull { t -> kept.firstOrNull { t.fits(it.key) }?.let { k -> k to CloudflareTokens.endOf(t.expires) } }.filter { (k, end) -> k.expiresAt != end }
                        if (service == "Cloudflare" && late.isNotEmpty()) row {
                            LinkRow(Icons.Rounded.Event, Tint.ENV, if (late.size == 1) "Bring the end date to 1 kept token" else "Bring the end dates to ${late.size} kept tokens", late.joinToString(", ") { it.first.title }) {
                                late.forEach { (k, end) -> state.vault.saveApiKey(k.copy(expiresAt = end)) }
                                state.say(state.appScope, if (late.size == 1) "${late[0].first.title} now ends when Cloudflare says" else "${late.size} tokens now end when Cloudflare says")
                            }
                        }
                    }
                }
            }
        }
        if (watch.lists.isEmpty() && watch.errors.isEmpty())
            SoftNote(if (loading) "Reading the lists" else "Sign in to Vercel, Cloudflare or Neon and its tokens show here.", Tint.NEUTRAL, Icons.Rounded.Info)
        Section("Not listed")
        Group { row { LinkRow(Icons.Rounded.Info, Tint.NEUTRAL, "GitHub, Supabase and Netlify", "They don't let an app list your tokens, so a new one there can't be noticed") } }
        Spacer(Modifier.height(8.dp))
    }
}
