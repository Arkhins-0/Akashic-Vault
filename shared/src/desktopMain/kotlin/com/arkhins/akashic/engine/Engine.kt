package com.arkhins.akashic.engine

import com.arkhins.akashic.dev.sameValueKey
import com.arkhins.akashic.logins.strengthLabel
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.platform.DesktopPlatform
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.AccountState
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.UsageLog
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.screens.neonFree
import com.arkhins.akashic.vault.EnvFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.PrintStream
import java.util.concurrent.Executors

/**
 * The vault without a window, for the Windows app written in C#: the C# app draws everything and
 * asks this for what to show, one JSON line a request on stdin, one JSON line an answer on stdout.
 *
 * A request is {"id":1,"m":"unlock","p":{...}}; its answer {"id":1,"r":...} or {"id":1,"err":"..."}.
 * Unasked, it says {"ev":"vault"} when the vault changed, {"ev":"lock"} when it locked or opened,
 * and {"ev":"alerts"} when there is something new to tell.
 *
 * Secrets stay here unless asked for by name ("reveal"); "copy" puts one on the clipboard from here.
 */
object Engine {
    private val json = Json { ignoreUnknownKeys = true }

    fun run(args: Array<String>) {
        // Test runs keep away from the real vault: --data <folder>.
        args.indexOf("--data").takeIf { it >= 0 && it + 1 < args.size }?.let { System.setProperty("akashic.data", args[it + 1]) }
        // Only answers go to stdout; anything else printed goes to stderr.
        val out = PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8")
        System.setOut(System.err)
        val lock = Any()
        fun send(e: JsonElement) = synchronized(lock) { out.println(e.toString()); out.flush() }

        val state = AppState(DesktopPlatform(window = { null }, hideWindowWhile = { block -> block() }))
        // One thread for the vault: requests may wait on the network, but never run side by side.
        val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "engine").apply { isDaemon = true } }.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val api = Api(state)

        // Changes the C# app should hear about without asking.
        scope.launch {
            var changes = state.vault.changes.value
            var unlocked = state.vault.unlocked.value
            var alerts = state.alerts.size to state.alerts.firstOrNull()?.id
            var synced: Any? = state.sync.state.value
            while (true) {
                delay(700)
                if (state.vault.changes.value != changes) { changes = state.vault.changes.value; send(event("vault")) }
                if (state.vault.unlocked.value != unlocked) { unlocked = state.vault.unlocked.value; send(event("lock")) }
                val a = state.alerts.size to state.alerts.firstOrNull()?.id
                if (a != alerts) { alerts = a; send(event("alerts")) }
                if (state.sync.state.value != synced) { synced = state.sync.state.value; send(event("sync")) }
            }
        }
        // Sync the way the phone does: while open and signed in, now, after changes and every five minutes.
        scope.launch {
            var seen = -1L
            var last = 0L
            while (true) {
                delay(4_000)
                val on = state.vault.unlocked.value && state.account.state.value is AccountState.SignedIn
                if (!on) { seen = -1L; continue }
                val now = state.vault.changes.value
                if (now != seen || nowMillis() - last > 5 * 60_000L) {
                    seen = now; last = nowMillis()
                    runCatching { state.sync.syncNow() }
                    seen = state.vault.changes.value
                }
            }
        }

        val input = BufferedReader(InputStreamReader(System.`in`, Charsets.UTF_8))
        while (true) {
            val line = input.readLine() ?: break
            if (line.isBlank()) continue
            val req = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull() ?: continue
            val id = req["id"]
            val m = (req["m"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val p = req["p"] as? JsonObject ?: JsonObject(emptyMap())
            scope.launch {
                val answer = try {
                    buildJsonObject { put("id", id ?: JsonNull); put("r", api.call(m, p)) }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    buildJsonObject { put("id", id ?: JsonNull); put("err", e.message ?: e::class.simpleName ?: "Failed") }
                }
                send(answer)
            }
        }
        // The window closed: lock and go.
        runBlocking(dispatcher) { runCatching { state.lock() } }
        kotlin.system.exitProcess(0)
    }

    private fun event(name: String) = buildJsonObject { put("ev", name) }
}

/** What the C# app can ask. Every answer is plain JSON; no secret leaves unless asked for by name. */
internal class Api(private val state: AppState) {
    private val v get() = state.vault

    suspend fun call(m: String, p: JsonObject): JsonElement = when (m) {
        "status" -> status()
        "create" -> JsonPrimitive(v.create(p.s("password").toCharArray()))
        "unlock" -> JsonPrimitive(v.unlock(p.s("password").toCharArray()).also { if (it) state.applyPendingPick() })
        "lock" -> { state.lock(); JsonPrimitive(true) }
        "away" -> { state.onBackground(); JsonPrimitive(true) }
        "back" -> { state.onForeground(); JsonPrimitive(v.unlocked.value) }
        "counts" -> counts()
        "demo" -> JsonPrimitive(EngineDemo.fill(state))
        "codes" -> codes()
        "list" -> JsonArray(Lists.rows(state, p.s("kind")))
        "detail" -> Details.of(state, p.s("kind"), p.s("id")) ?: JsonNull
        "reveal" -> JsonPrimitive(Details.secret(state, p.s("kind"), p.s("id"), p.s("k")) ?: throw IllegalStateException("Not found"))
        "copy" -> {
            val value = Details.secret(state, p.s("kind"), p.s("id"), p.s("k")) ?: throw IllegalStateException("Not found")
            val seconds = state.settings.state.value.clipboardClearSeconds
            state.platform.clipboard.copySecret(value, seconds * 1000L)
            JsonPrimitive(seconds)
        }
        "search" -> JsonArray(Lists.search(state, p.s("q")))
        "recent" -> JsonArray(Lists.recent(state, 8))
        "alerts" -> alerts()
        "seen" -> { state.unread = 0; JsonPrimitive(true) }
        "checkup" -> checkup()
        "sync" -> Setup.sync(state)
        "syncNow" -> { state.sync.syncNow(); Setup.sync(state) }
        "project" -> Projects.of(state, p.s("id")) ?: JsonNull
        "neon" -> neon()
        // Adding, changing and deleting items.
        "form" -> Forms.of(state, p.s("kind"), p.s("id"))
        "save" -> JsonPrimitive(Forms.save(state, p.s("kind"), p.s("id"), Given(p["v"] as? JsonObject ?: JsonObject(emptyMap()))))
        "delete" -> JsonPrimitive(Forms.delete(state, p.s("kind"), ids(p)))
        "bin" -> Forms.bin(state)
        "restore" -> JsonPrimitive(v.restoreFromBin(ids(p)))
        "binDelete" -> { v.deleteFromBin(ids(p)); JsonPrimitive(true) }
        "binEmpty" -> { v.emptyBin(); JsonPrimitive(true) }
        // Settings, the account and sync.
        "settings" -> Setup.settings(state)
        "setSettings" -> { Setup.change(state, p); status() }
        "account" -> Setup.account(state, p.s("do"), p)
        "changePassword" -> JsonPrimitive(Setup.changePassword(state, p.s("current"), p.s("next")))
        "newRecoveryCode" -> JsonPrimitive(Setup.newRecoveryCode(state, p.s("password")))
        "changelog" -> Setup.changelog()
        // Yggdrasil.
        "family" -> Tree.map(state)
        "face" -> Tree.face(state, p.s("id"))
        "person" -> Tree.person(state, p.s("id"))
        "personSave" -> JsonPrimitive(Tree.save(state, p))
        "personAdd" -> JsonPrimitive(Tree.add(state, p))
        "personFind" -> Tree.find(state, p.s("q"), p.s("of"))
        "personClose" -> JsonPrimitive(Tree.close(state, p.s("a"), p.s("b")))
        "personDisconnect" -> { Tree.disconnect(state, p.s("a"), p.s("b")); JsonPrimitive(true) }
        "personMarriage" -> { Tree.marriage(state, p); JsonPrimitive(true) }
        "personRemove" -> { Tree.remove(state, p.s("id")); JsonPrimitive(true) }
        "treeStart" -> JsonPrimitive(Tree.start(state, p.s("id")))
        "treeMerge" -> { Tree.merge(state, p.s("tree"), p.s("into")); JsonPrimitive(true) }
        "treeLook" -> { Tree.look(state, p.s("tree"), (p["name"] as? JsonPrimitive)?.contentOrNull, (p["tint"] as? JsonPrimitive)?.contentOrNull); JsonPrimitive(true) }
        "treePlace" -> JsonPrimitive(Tree.place(state, p.s("tree"), num(p, "dx"), num(p, "dy")))
        "treeTidy" -> { Tree.tidy(state, num(p, "across")); JsonPrimitive(true) }
        "familyUndo" -> JsonPrimitive(Tree.undo(state))
        else -> throw IllegalArgumentException("No such request: $m")
    }

    private fun num(p: JsonObject, k: String): Float = (p[k] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: 0f

    private fun ids(p: JsonObject): List<String> = (p["ids"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { it.isNotEmpty() }

    private fun status() = buildJsonObject {
        put("exists", v.exists)
        put("unlocked", v.unlocked.value)
        put("version", com.arkhins.akashic.update.AppInfo.full())
        put("theme", theme())
    }

    /** The look the user picked on any device: accent, light or dark, OLED black, and the sky. */
    private fun theme() = buildJsonObject {
        val set = state.settings.state.value
        fun hex(c: Long) = "#" + (c and 0xFFFFFFFF).toString(16).padStart(8, '0').uppercase()
        val a = com.arkhins.akashic.ui.theme.accentColors(set.theme)
        put("name", set.theme.name)
        put("accentDark", hex(a[0])); put("onAccentDark", hex(a[1])); put("accentLight", hex(a[2])); put("onAccentLight", hex(a[3]))
        put("dark", set.darkMode.name)
        put("oled", set.oled)
        put("sky", set.sky)
        put("skyMinute", set.skyMinute)
    }

    private fun counts() = buildJsonObject {
        put("codes", v.entries.value.size)
        put("logins", v.logins.value.size)
        put("recovery", v.entries.value.count { it.backupCodes.isNotEmpty() })
        put("cards", v.cards.value.size)
        put("banks", v.bankAccounts.value.size)
        put("upi", v.upiApps.value.size)
        put("passcodes", v.passcodes.value.size)
        put("contacts", v.contacts.value.size)
        put("ids", v.idDocs.value.size)
        put("vehicles", v.vehicles.value.size)
        put("family", v.family.value.size)
        put("projects", v.projects.value.size)
        put("sets", v.envFiles.value.size)
        put("keys", v.apiKeys.value.size)
        put("keystores", v.keystores.value.size)
        put("bin", v.binSize.value)
        put("unread", state.unread)
    }

    private fun codes(): JsonArray {
        val now = nowMillis()
        return buildJsonArray {
            v.entries.value.sortedBy { it.title.lowercase() }.forEach { e ->
                add(buildJsonObject {
                    put("id", e.id); put("issuer", e.issuer); put("account", e.account); put("title", e.title)
                    val code = runCatching { Otp.code(e, now) }.getOrDefault("")
                    put("code", code)
                    if (e.type == OtpType.TOTP) {
                        put("next", runCatching { Otp.code(e, now + e.period * 1000L) }.getOrDefault(""))
                        put("left", Otp.remainingSeconds(e.period, now))
                        put("period", e.period)
                    }
                    put("color", Lists.brandColor(e.issuer))
                    put("logo", brandLogo(e.issuer))
                    put("recovery", e.backupLeft)
                    put("tags", JsonArray(e.tags.map(::JsonPrimitive)))
                })
            }
        }
    }

    private fun alerts() = buildJsonObject {
        put("unread", state.unread)
        put("list", JsonArray(state.alerts.toList().map { a ->
            buildJsonObject { put("id", a.id); put("kind", a.kind.name); put("title", a.title); put("text", a.text); put("open", a.open) }
        }))
    }

    private fun checkup() = buildJsonObject {
        val logins = v.logins.value.filter { it.password.isNotEmpty() }
        val reused = logins.groupBy { it.password }.values.filter { it.size > 1 }.sumOf { it.size }
        val weak = logins.count { strengthLabel(it.password).second <= 1 }
        val findings = runCatching { com.arkhins.akashic.dev.Checkup.run(v.envFiles.value, v.apiKeys.value, v.keystores.value, projects = v.projects.value) }.getOrDefault(emptyList())
        val total = logins.size.coerceAtLeast(1)
        val score = (100 - (reused * 40 + weak * 30) / total - findings.size.coerceAtMost(20)).coerceIn(0, 100)
        put("score", score)
        put("reused", reused)
        put("weak", weak)
        put("findings", findings.size)
    }

    private suspend fun neon(): JsonObject {
        state.neon.load()
        val s = state.neon.state.value
        val c = state.neon.client
        val t = state.neon.token()
        if (s !is KeyState.SignedIn || c == null || t == null) return buildJsonObject { put("signedIn", false) }
        val projects = c.projects(t, state.neon.orgId())
        state.usage.record(UsageLog.neon(projects))
        val plan = runCatching { c.plan(t) }.getOrNull()
        return buildJsonObject {
            put("signedIn", true)
            put("org", s.orgName.ifBlank { s.name })
            put("plan", plan.orEmpty())
            put("free", neonFree(plan))
            put("projects", JsonArray(projects.map { pr ->
                buildJsonObject {
                    put("id", pr.id); put("name", pr.name); put("region", pr.region); put("pg", pr.pgVersion)
                    put("storage", pr.storageBytes); put("compute", pr.computeSeconds)
                    put("inVault", v.envFiles.value.any { com.arkhins.akashic.dev.DbSets.isNeon(it) && it.remoteId.substringBefore('/') == pr.id })
                    put("storageDays", days(state.usage.series(UsageLog.neonStorage(pr.id))))
                }
            }))
        }
    }

    private fun days(marks: List<com.arkhins.akashic.sync.UsageMark>) = JsonArray(marks.map { m -> buildJsonArray { add(JsonPrimitive(m.day)); add(JsonPrimitive(m.value)) } })
}

internal fun JsonObject.s(k: String): String = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()

/** "GitHub Actions · production", ".env file · dev": what a set is and its part. */
internal fun EnvFile.where(): String {
    val known = com.arkhins.akashic.dev.Service.of(kind)
    val name = if (kind == "other" && service.isNotBlank()) service else known.label
    return listOf(name, label.ifBlank { environment }).filter { it.isNotBlank() }.joinToString(" · ")
}

/** A set's place in a project's grid: what it is and its part. */
internal fun EnvFile.placeLabel(): String = where().ifBlank { environment.ifBlank { "Set" } }

/** Whether two values are the same, the way the app compares them. */
internal fun same(a: String, b: String) = sameValueKey(a) == sameValueKey(b)

/** "#RRGGBB" of a known brand, or "". */
/** A brand's mark as SVG path data (24-unit box), or "" when the app has none for the name. */
internal fun brandLogo(name: String): String = Brands.find(name)?.path.orEmpty()

internal fun brandHex(name: String): String = Brands.find(name)?.hex?.let { "#" + (it and 0xFFFFFF).toString(16).padStart(6, '0') }.orEmpty()
