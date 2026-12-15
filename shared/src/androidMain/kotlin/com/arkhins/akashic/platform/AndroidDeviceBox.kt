package com.arkhins.akashic.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The hourly check's box: one file, sealed with an AES key that lives in the Android Keystore.
 * The key never leaves the device's secure hardware and needs no unlock, so the check can read the
 * box while the vault is locked; copied off the device, the file is unreadable. Writing null
 * deletes the file and the key.
 */
class AndroidDeviceBox(context: Context) : DeviceBox {
    private val file = File(context.filesDir, "hourly.bin")
    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    @Synchronized
    override fun read(): String? = runCatching {
        if (!file.isFile) return null
        val key = keyStore.getKey(ALIAS, null) as? SecretKey ?: return null
        val bytes = file.readBytes()
        if (bytes.size <= IV) return null
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV)) }
        cipher.doFinal(bytes, IV, bytes.size - IV).decodeToString()
    }.getOrNull()

    @Synchronized
    override fun write(text: String?) {
        runCatching {
            if (text == null) {
                file.delete()
                if (keyStore.containsAlias(ALIAS)) keyStore.deleteEntry(ALIAS)
                return
            }
            val key = keyStore.getKey(ALIAS, null) as? SecretKey ?: newKey()
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key) }
            val sealed = cipher.iv + cipher.doFinal(text.encodeToByteArray())
            // Written whole or not at all: a half-written box would lose the sign-ins.
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(sealed)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    private fun newKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private companion object {
        const val ALIAS = "akashic_hourly"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
