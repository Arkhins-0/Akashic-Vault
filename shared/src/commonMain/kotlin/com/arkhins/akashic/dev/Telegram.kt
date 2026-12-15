package com.arkhins.akashic.dev

import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.sync.Http
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** The important facts about a bot, read from what Telegram said (getMe, getWebhookInfo, getMyCommands, descriptions). */
class TelegramBotInfo(
    val id: Long,
    val name: String,
    val username: String?,
    /** Label to value, in the order to show them. */
    val about: List<Pair<String, String>>,
    val webhook: List<Pair<String, String>>,
    /** "/start" to "Start the bot". */
    val commands: List<Pair<String, String>>,
    /** When it was asked, as year-month-day. */
    val checkedAt: String? = null,
)

/**
 * Telegram details that can be read from what's saved, and an optional check with the Bot API.
 *
 * A bot token (from @BotFather) looks like `123456789:AAH…`: the number before the colon is the
 * bot's ID. An app's `api_id` and `api_hash` (from my.telegram.org) are for user-account clients
 * such as Telethon, Pyrogram and TDLib; the hash is 32 hex characters.
 */
object Telegram {
    private val TOKEN = Regex("""^(\d{5,15}):([A-Za-z0-9_-]{30,})$""")
    private val API_HASH = Regex("""^[0-9a-f]{32}$""")
    private val json = Json { ignoreUnknownKeys = true }

    fun isBotToken(value: String) = TOKEN.matches(value.trim())
    fun isApiHash(value: String) = API_HASH.matches(value.trim())

    /** The bot's ID, the number at the start of its token. */
    fun botId(token: String): String? = TOKEN.matchEntire(token.trim())?.groupValues?.get(1)

    /** Thrown with a sentence for the person when Telegram can't be asked or refuses. */
    class Problem(message: String) : Exception(message)

    /**
     * Asks Telegram about the bot and returns everything it said as one JSON object (bot, webhook,
     * commands, descriptions), to keep with the token. Sends the token to api.telegram.org only.
     */
    suspend fun check(http: Http, token: String, checkedAt: String = ""): JsonObject {
        val me = call(http, token, "getMe") as? JsonObject ?: throw Problem("Telegram sent back something unexpected.")
        val webhook = runCatching { call(http, token, "getWebhookInfo") as? JsonObject }.getOrNull()
        val commands = runCatching { call(http, token, "getMyCommands") as? JsonArray }.getOrNull()
        val description = runCatching { (call(http, token, "getMyDescription") as? JsonObject)?.str("description") }.getOrNull()
        val short = runCatching { (call(http, token, "getMyShortDescription") as? JsonObject)?.str("short_description") }.getOrNull()
        return buildJsonObject {
            put("bot", me)
            webhook?.let { put("webhook", it) }
            commands?.let { put("commands", it) }
            description?.let { put("description", it) }
            short?.let { put("short_description", it) }
            if (checkedAt.isNotEmpty()) put("checked_at", checkedAt)
        }
    }

    /** The important facts from what [check] returned, for the top of the page. */
    fun read(raw: JsonObject): TelegramBotInfo {
        val me = raw["bot"] as? JsonObject ?: JsonObject(emptyMap())
        val webhook = raw["webhook"] as? JsonObject
        val commands = raw["commands"] as? JsonArray
        val description = raw.str("description")
        val short = raw.str("short_description")
        val id = (me["id"] as? JsonPrimitive)?.longOrNull ?: 0
        val username = me.str("username")
        val about = buildList {
            add("Bot ID" to id.toString())
            me.str("first_name")?.let { add("Name" to it) }
            username?.let { add("Username" to "@$it"); add("Link" to "https://t.me/$it") }
            short?.let { add("Short description" to it) }
            description?.let { add("Description" to it) }
            me.bool("can_join_groups")?.let { add("Groups" to if (it) "Can be added to groups" else "Can't be added to groups") }
            me.bool("can_read_all_group_messages")?.let {
                add("Privacy mode" to if (it) "Off: reads every message in its groups" else "On: sees only commands, mentions and replies in groups")
            }
            me.bool("supports_inline_queries")?.let { add("Inline mode" to if (it) "On" else "Off") }
            me.bool("can_connect_to_business")?.let { add("Telegram Business" to if (it) "Can be connected to business accounts" else "Not for business accounts") }
            me.bool("has_main_web_app")?.let { add("Main Mini App" to if (it) "Set up" else "None") }
            // Anything newer the Bot API adds, spelled out from its name.
            val shown = setOf("id", "is_bot", "first_name", "last_name", "username", "can_join_groups", "can_read_all_group_messages",
                "supports_inline_queries", "can_connect_to_business", "has_main_web_app", "language_code")
            me.filterKeys { it !in shown }.forEach { (k, v) ->
                val p = v as? JsonPrimitive ?: return@forEach
                val text = p.booleanOrNull?.let { if (it) "Yes" else "No" } ?: p.contentOrNull ?: return@forEach
                add(k.replace('_', ' ').replaceFirstChar { it.uppercase() } to text)
            }
        }
        val hook = buildList {
            if (webhook == null) return@buildList
            val url = webhook.str("url")
            add("Webhook" to (url ?: "None: the bot gets updates by polling getUpdates"))
            (webhook["pending_update_count"] as? JsonPrimitive)?.longOrNull?.let { add("Waiting updates" to it.toString()) }
            webhook.str("ip_address")?.let { add("Webhook IP address" to it) }
            (webhook["max_connections"] as? JsonPrimitive)?.longOrNull?.let { add("Max connections" to it.toString()) }
            webhook.bool("has_custom_certificate")?.takeIf { it }?.let { add("Certificate" to "Its own, uploaded") }
            (webhook["allowed_updates"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.takeIf { it.isNotEmpty() }
                ?.let { add("Update types" to it.joinToString(", ")) }
            val errorAt = (webhook["last_error_date"] as? JsonPrimitive)?.longOrNull
            webhook.str("last_error_message")?.let { add("Last error" to it + (errorAt?.let { at -> " (${formatDate(at * 1000)})" } ?: "")) }
        }
        val cmds = commands.orEmpty().mapNotNull { c ->
            val o = c as? JsonObject ?: return@mapNotNull null
            val name = o.str("command") ?: return@mapNotNull null
            "/$name" to (o.str("description") ?: "")
        }
        return TelegramBotInfo(id, me.str("first_name") ?: username ?: id.toString(), username, about, hook, cmds, raw.str("checked_at"))
    }

    private suspend fun call(http: Http, token: String, method: String): JsonElement? {
        val res = try {
            http.post("https://api.telegram.org/bot${token.trim()}/$method", "{}")
        } catch (e: Exception) {
            throw Problem("Couldn't reach Telegram. Check the connection and try again.")
        }
        val body = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull()
            ?: throw Problem("Telegram sent back something unexpected (HTTP ${res.status}).")
        if ((body["ok"] as? JsonPrimitive)?.booleanOrNull == true) return body["result"]
        val code = (body["error_code"] as? JsonPrimitive)?.longOrNull
        val text = body.str("description") ?: "Error $code"
        throw Problem(
            when (code) {
                401L -> "Telegram doesn't accept this token. It may have been revoked in @BotFather, or mistyped."
                404L -> "Telegram doesn't know this token. Check it was copied whole."
                429L -> "Telegram asks to slow down. Try again in a minute."
                else -> "Telegram said: $text"
            }
        )
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
}
