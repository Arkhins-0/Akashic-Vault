package com.arkhins.akashic.engine

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.AccountState
import com.arkhins.akashic.sync.AuthException
import com.arkhins.akashic.sync.SyncState
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.theme.accentColors
import com.arkhins.akashic.update.AppInfo
import com.arkhins.akashic.update.Changelog
import com.arkhins.akashic.vault.DarkMode
import com.arkhins.akashic.vault.SettingsStore
import com.arkhins.akashic.vault.ThemeId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Settings, the account and sync, the master password and What's new, for the C# app's Settings page. */
internal object Setup {
    private fun hex(c: Long) = "#" + (c and 0xFFFFFFFF).toString(16).padStart(8, '0').uppercase()

    private fun choices(list: List<Pair<Int, String>>) = JsonArray(list.map { (v, l) -> buildJsonObject { put("v", v); put("l", l) } })

    fun settings(state: AppState): JsonObject = buildJsonObject {
        val s = state.settings.state.value
        put("theme", s.theme.name)
        put("themes", JsonArray(ThemeId.entries.map { t ->
            val a = accentColors(t)
            buildJsonObject { put("id", t.name); put("label", t.label); put("dark", hex(a[0])); put("light", hex(a[2])) }
        }))
        put("dark", s.darkMode.name)
        put("darkChoices", JsonArray(DarkMode.entries.map { d -> buildJsonObject { put("v", d.name); put("l", d.label) } }))
        put("oled", s.oled)
        put("sky", s.sky)
        put("skyMinute", s.skyMinute)
        put("autoLock", s.autoLockSeconds)
        put("autoLockChoices", choices(SettingsStore.AUTO_LOCK_CHOICES))
        put("clipboard", s.clipboardClearSeconds)
        put("clipboardChoices", choices(SettingsStore.CLIPBOARD_CHOICES))
        put("version", AppInfo.full())
        put("items", state.vault.savedCount())
        put("bin", state.vault.binSize.value)
    }

    /** Changes the settings named in [p]; the rest stay. */
    fun change(state: AppState, p: JsonObject) {
        fun str(k: String) = (p[k] as? JsonPrimitive)?.contentOrNull
        fun bool(k: String) = (p[k] as? JsonPrimitive)?.booleanOrNull
        fun int(k: String) = (p[k] as? JsonPrimitive)?.intOrNull
        state.settings.update { s ->
            var n = s
            str("theme")?.let { t -> ThemeId.entries.firstOrNull { it.name == t }?.let { n = n.copy(theme = it) } }
            str("dark")?.let { d -> DarkMode.entries.firstOrNull { it.name == d }?.let { n = n.copy(darkMode = it) } }
            bool("oled")?.let { n = n.copy(oled = it) }
            bool("sky")?.let { n = n.copy(sky = it) }
            int("skyMinute")?.let { n = n.copy(skyMinute = it.coerceIn(-1, 1439)) }
            int("autoLock")?.let { v -> if (SettingsStore.AUTO_LOCK_CHOICES.any { it.first == v }) n = n.copy(autoLockSeconds = v) }
            int("clipboard")?.let { v -> if (SettingsStore.CLIPBOARD_CHOICES.any { it.first == v }) n = n.copy(clipboardClearSeconds = v) }
            n
        }
    }

    /** Where the account and sync stand. */
    fun sync(state: AppState): JsonObject = buildJsonObject {
        state.account.load()
        when (val a = state.account.state.value) {
            AccountState.NotSetUp -> put("account", "none")
            AccountState.SignedOut -> put("account", "out")
            is AccountState.Unverified -> {
                put("account", "unverified"); put("email", a.email)
                put("resendIn", ((state.account.resendAllowedAt - nowMillis()) / 1000).coerceAtLeast(0))
            }
            is AccountState.SignedIn -> { put("account", "in"); put("email", a.email); put("name", a.name) }
        }
        put("signedIn", state.account.state.value is AccountState.SignedIn)
        when (val s = state.sync.state.value) {
            is SyncState.Synced -> { put("state", "synced"); put("at", s.at) }
            SyncState.Working -> put("state", "working")
            is SyncState.Failed -> { put("state", "failed"); put("why", s.message) }
            is SyncState.OtherVault -> { put("state", "other"); put("device", s.device) }
            else -> put("state", "idle")
        }
    }

    /** Signing in and out, and what to do about another vault in the cloud. An error says Firebase's own reason. */
    suspend fun account(state: AppState, what: String, p: JsonObject): JsonElement {
        try {
            when (what) {
                "signIn" -> state.account.signIn(p.s("email").trim(), p.s("password"))
                "signUp" -> state.account.create(p.s("email").trim(), p.s("password"))
                "signOut" -> { state.account.signOut(); state.sync.reset() }
                "resend" -> state.account.resendVerification()
                "verified" -> return JsonPrimitive(state.account.checkVerified())
                "reset" -> state.account.sendPasswordReset(p.s("email").trim())
                "joinCloud" -> if (!state.sync.joinCloudVault(p.s("password"))) throw IllegalStateException("That master password doesn't open the vault in this account.")
                "dropCloud" -> state.sync.deleteCloudCopy()
                else -> throw IllegalArgumentException("No such request: $what")
            }
        } catch (e: AuthException) {
            throw IllegalStateException(e.text)
        }
        return sync(state)
    }

    suspend fun changePassword(state: AppState, current: String, next: String): Boolean {
        if (next.length < 8) throw IllegalArgumentException("At least 8 characters.")
        if (!state.vault.changePassword(current.toCharArray(), next.toCharArray())) throw IllegalStateException("That isn't the current password.")
        return true
    }

    suspend fun newRecoveryCode(state: AppState, password: String): String =
        state.vault.newRecoveryCode(password.toCharArray()) ?: throw IllegalStateException("That isn't the password.")

    fun changelog(): JsonArray = JsonArray(Changelog.shown().map { r ->
        buildJsonObject {
            put("version", r.version); put("date", r.date)
            put("groups", JsonArray(r.groups.map { g ->
                buildJsonObject { put("title", g.title.orEmpty()); put("lines", JsonArray(g.lines.map(::JsonPrimitive))) }
            }))
        }
    })
}
