package com.arkhins.akashic.android.autofill

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.arkhins.akashic.vault.LoginItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * What autofill needs to fill while the vault is locked: each login's addresses, name, username and
 * password, and nothing else of the vault. One file, sealed by an AES key that the device's secure
 * hardware keeps. The key works only while the phone itself is unlocked, so the file can't be read
 * off the device or from a locked phone. Written each time the logins change while the vault is
 * open; deleted with its key when "Fill while locked" is turned off.
 */
object LockedFill {
    private const val ALIAS = "akashic_locked_fill"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV = 12
    private const val FILE = "locked_fill.bin"

    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    private fun file(context: Context) = File(context.noBackupFilesDir, FILE)

    /** The phone has a PIN, pattern, password or fingerprint lock: without one, nothing is filled while locked. */
    fun usable(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    @Synchronized
    fun read(context: Context): List<LoginItem>? = runCatching {
        val f = file(context)
        if (!f.isFile) return null
        val key = keyStore.getKey(ALIAS, null) as? SecretKey ?: return null
        val bytes = f.readBytes()
        if (bytes.size <= IV) return null
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV)) }
        val arr = JSONArray(cipher.doFinal(bytes, IV, bytes.size - IV).decodeToString())
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val more = o.optJSONArray("more")
            LoginItem(
                id = o.optString("id"), name = o.optString("name"), url = o.optString("url"),
                username = o.optString("user"), password = o.optString("pass"), updatedAt = o.optLong("at"),
                moreUrls = if (more == null) emptyList() else List(more.length()) { more.getString(it) },
            )
        }
    }.getOrNull()

    @Synchronized
    fun write(context: Context, logins: List<LoginItem>) {
        runCatching {
            if (!usable(context)) { clear(context); return }
            val arr = JSONArray()
            // Only logins that can be offered somewhere: a site or an app, and a password.
            logins.filter { it.password.isNotEmpty() && (it.url.isNotBlank() || it.moreUrls.isNotEmpty()) }.forEach { l ->
                arr.put(
                    JSONObject().put("id", l.id).put("name", l.name).put("url", l.url).put("user", l.username)
                        .put("pass", l.password).put("at", l.updatedAt).put("more", JSONArray(l.moreUrls)),
                )
            }
            val key = keyStore.getKey(ALIAS, null) as? SecretKey ?: newKey()
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key) }
            val sealed = cipher.iv + cipher.doFinal(arr.toString().encodeToByteArray())
            // Written whole or not at all.
            val f = file(context)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeBytes(sealed)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    @Synchronized
    fun clear(context: Context) {
        runCatching {
            file(context).delete()
            if (keyStore.containsAlias(ALIAS)) keyStore.deleteEntry(ALIAS)
        }
    }

    fun exists(context: Context): Boolean = file(context).isFile

    private fun newKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            // Usable only while the phone is unlocked: a locked phone can't open the copy.
            .setUnlockedDeviceRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }
}
