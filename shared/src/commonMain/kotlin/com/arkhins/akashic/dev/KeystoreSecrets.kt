package com.arkhins.akashic.dev

import com.arkhins.akashic.keystore.decodeBase64Loose
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.KeystoreItem

/**
 * A keystore kept as CI secrets: the base64 file and, when the set has them, the keys holding its
 * store password, alias and key password (ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS…).
 */
class KeystoreSecret(
    val fileKey: String,
    val bytes: ByteArray,
    val storePasswordKey: String?,
    val aliasKey: String?,
    val keyPasswordKey: String?,
) {
    fun value(entries: List<EnvEntry>, key: String?): String =
        key?.let { k -> entries.firstOrNull { it.key == k }?.value }.orEmpty()
}

object KeystoreSecrets {
    private val storePassword = Regex("(KEY_?STORE|STORE)_?PASS(WORD|WD)?$")
    private val alias = Regex("ALIAS$")
    private val keyPassword = Regex("(^|_)KEY_?PASS(WORD|WD)?$")

    /** A name made for a keystore file: ANDROID_KEYSTORE_BASE64, RELEASE_KEYSTORE, UPLOAD_JKS_B64, STORE_FILE… */
    private val fileName = Regex("(KEY_?STORE|JKS)(_?(FILE|JKS|P12|BASE_?64|B64|ENCODED|DATA|CONTENT))*$|(^|_)STORE_FILE(_?(BASE_?64|B64))?$")

    private fun secretFor(e: EnvEntry, entries: List<EnvEntry>, bytes: ByteArray): KeystoreSecret {
        val keys = entries.map { it.key }.filter { it != e.key }
        fun pick(r: Regex, not: Regex? = null) =
            keys.filter { k -> r.containsMatchIn(k.uppercase()) && (not == null || !not.containsMatchIn(k.uppercase())) }
                .maxByOrNull { commonPrefix(it, e.key) }
        return KeystoreSecret(e.key, bytes, pick(storePassword), pick(alias), pick(keyPassword, storePassword))
    }

    /** Every keystore file in [entries], each with the sibling keys that go with it. */
    fun find(entries: List<EnvEntry>): List<KeystoreSecret> =
        entries.mapNotNull { e ->
            val kind = Inspect.value(e.value)?.kind ?: return@mapNotNull null
            if (!kind.startsWith("Keystore file")) return@mapNotNull null
            val bytes = decodeBase64Loose(e.value) ?: return@mapNotNull null
            secretFor(e, entries, bytes)
        }

    /**
     * Names made for a keystore file that hold nothing yet, known by the name alone, each with the
     * sibling keys that go with it. Their [KeystoreSecret.bytes] are empty.
     */
    fun slots(entries: List<EnvEntry>): List<KeystoreSecret> =
        entries.filter { it.value.isBlank() && fileName.containsMatchIn(it.key.uppercase()) }.map { secretFor(it, entries, ByteArray(0)) }

    /** The keys beside the file that hold nothing yet. */
    fun emptyCompanions(entries: List<EnvEntry>, secret: KeystoreSecret): List<String> =
        companions(secret).filter { k -> entries.firstOrNull { it.key == k }?.value.isNullOrEmpty() }

    /** Like [fill], but a key that already has a value keeps it. */
    fun fillEmpty(entries: List<EnvEntry>, secret: KeystoreSecret, ks: KeystoreItem, alias: String? = null): List<EnvEntry> =
        entries.zip(fill(entries, secret, ks, alias)) { old, new -> if (old.value.isEmpty()) new else old }

    /** The saved keystore holding exactly this file, if there is one. */
    fun match(secret: KeystoreSecret, keystores: List<KeystoreItem>): KeystoreItem? =
        keystores.firstOrNull { ks -> decodeBase64Loose(ks.file)?.contentEquals(secret.bytes) == true }

    /** [entries] with the file, store password, alias and key password set from [ks], using its key [alias] (the first key when null). */
    fun fill(entries: List<EnvEntry>, secret: KeystoreSecret, ks: KeystoreItem, alias: String? = null): List<EnvEntry> {
        val key = ks.aliases.firstOrNull { it.alias == alias } ?: ks.aliases.firstOrNull { it.isKey } ?: ks.aliases.firstOrNull()
        return fillValues(
            entries.map { if (it.key == secret.fileKey) it.copy(value = ks.file) else it }, secret,
            ks.storePassword, key?.alias.orEmpty(), key?.keyPassword?.ifEmpty { ks.storePassword }.orEmpty(),
        )
    }

    /** [entries] with the keys beside the file set; empty values leave a key as it is. */
    fun fillValues(entries: List<EnvEntry>, secret: KeystoreSecret, storePassword: String, alias: String, keyPassword: String): List<EnvEntry> {
        val values = buildMap {
            if (storePassword.isNotEmpty()) secret.storePasswordKey?.let { put(it, storePassword) }
            if (alias.isNotEmpty()) secret.aliasKey?.let { put(it, alias) }
            if (keyPassword.isNotEmpty()) secret.keyPasswordKey?.let { put(it, keyPassword) }
        }
        return entries.map { e -> values[e.key]?.let { e.copy(value = it) } ?: e }
    }

    /** The keys that go with the file: store password, alias, key password, those the set has. */
    fun companions(secret: KeystoreSecret): List<String> = listOfNotNull(secret.storePasswordKey, secret.aliasKey, secret.keyPasswordKey)

    private fun commonPrefix(a: String, b: String): Int {
        var i = 0
        while (i < a.length && i < b.length && a[i].equals(b[i], true)) i++
        return i
    }
}
