package com.arkhins.akashic.keystore

import com.arkhins.akashic.dev.EnvParser
import com.arkhins.akashic.dev.KeystoreSecrets
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeystoreSecretsTest {
    private val now = 1_800_000_000_000
    private val jks = KeystoreMaker.make(NewKeystore("JKS", "upload", "storepass1", "", KeyType.EC_256, 25, "ZZ Test"), now)

    private fun set(file: String) = listOf(
        EnvEntry(key = "ANDROID_KEYSTORE_BASE64", value = file),
        EnvEntry(key = "ANDROID_KEYSTORE_PASSWORD", value = "storepass1"),
        EnvEntry(key = "ANDROID_KEY_ALIAS", value = "upload"),
        EnvEntry(key = "ANDROID_KEY_PASSWORD", value = "storepass1"),
        EnvEntry(key = "OTHER", value = "x", secret = false),
    )

    @Test fun knowsAKeystoreNameBeforeItHoldsAnything() {
        val entries = set("").map { if (it.key == "OTHER") it else it.copy(value = "") }
        assertEquals(emptyList(), KeystoreSecrets.find(entries).map { it.fileKey })
        val slot = KeystoreSecrets.slots(entries).single()
        assertEquals("ANDROID_KEYSTORE_BASE64", slot.fileKey)
        assertEquals(listOf("ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD"), KeystoreSecrets.companions(slot))
        assertEquals(3, KeystoreSecrets.emptyCompanions(entries, slot).size)
        // A password, an alias, a path and a store that isn't a keystore are not files.
        val names = listOf("ZZ_KEYSTORE_PASSWORD", "ZZ_KEY_ALIAS", "ZZ_KEYSTORE_PATH", "APP_STORE", "ZZ_RELEASE_KEYSTORE", "ZZ_UPLOAD_JKS_B64", "ZZ_STORE_FILE")
        assertEquals(listOf("ZZ_RELEASE_KEYSTORE", "ZZ_UPLOAD_JKS_B64", "ZZ_STORE_FILE"), KeystoreSecrets.slots(names.map { EnvEntry(key = it, value = "") }).map { it.fileKey })
        // A name that already holds something is left alone.
        assertEquals(0, KeystoreSecrets.slots(listOf(EnvEntry(key = "ZZ_KEYSTORE_BASE64", value = "release.jks"))).size)

        val ks = KeystoreItem(id = "k1", name = "ZZ key", fileName = "zz.jks", format = "JKS", file = Vault.b64(jks), storePassword = "storepass1",
            aliases = (KeystoreReader.read(jks, "storepass1") as KeystoreRead.Opened).aliases)
        val filled = KeystoreSecrets.fill(entries, slot, ks).associate { it.key to it.value }
        assertEquals(Vault.b64(jks), filled["ANDROID_KEYSTORE_BASE64"])
        assertEquals("storepass1", filled["ANDROID_KEYSTORE_PASSWORD"])
        assertEquals("upload", filled["ANDROID_KEY_ALIAS"])
        // Filling only the empty ones keeps a value that is already there.
        val half = entries.map { if (it.key == "ANDROID_KEY_ALIAS") it.copy(value = "mine") else it }
        assertEquals("mine", KeystoreSecrets.fillEmpty(half, slot, ks).first { it.key == "ANDROID_KEY_ALIAS" }.value)
    }

    @Test fun fillsAnEmptyGoogleServicesName() {
        val gs = com.arkhins.akashic.dev.GoogleServicesSecrets
        val json = """{"project_info":{"project_id":"zz-test"},"client":[]}"""
        val firebase = com.arkhins.akashic.vault.EnvFile(id = "f1", project = "ZZ", environment = "android", entries = emptyList(), projectId = "p1", source = json)
        val other = firebase.copy(id = "f2", projectId = "p2")
        val plain = firebase.copy(id = "f3", source = "")
        val entries = listOf("GOOGLE_SERVICES_JSON", "GOOGLE_SERVICES_JSON_BASE64", "GOOGLE_CLIENT_ID", "ZZ_KEYSTORE_BASE64").map { EnvEntry(key = it, value = "") }
        assertEquals(listOf("GOOGLE_SERVICES_JSON", "GOOGLE_SERVICES_JSON_BASE64"), gs.slots(entries))
        // This project's file comes first; a set without the whole file is no source.
        assertEquals(listOf("f1", "f2"), gs.sources(listOf(plain, other, firebase), "p1").map { it.id })
        val filled = gs.fill(gs.fill(entries, "GOOGLE_SERVICES_JSON", firebase), "GOOGLE_SERVICES_JSON_BASE64", firebase).associate { it.key to it.value }
        assertEquals(json, filled["GOOGLE_SERVICES_JSON"])
        assertEquals(json, decodeBase64Loose(filled["GOOGLE_SERVICES_JSON_BASE64"]!!)!!.decodeToString())
        assertEquals("", filled["GOOGLE_CLIENT_ID"])

        // A set whose file wasn't kept still fills the name: the file is made from its values, every app in it.
        val values = listOf("apiKey" to "ZZkey", "projectId" to "zz-test", "messagingSenderId" to "123", "storageBucket" to "zz-test.example",
            "appId.com.zz.app" to "1:123:android:aa", "appId.com.zz.app.beta" to "1:123:android:bb").map { EnvEntry(it.first, it.second, secret = false) }
        val bare = com.arkhins.akashic.vault.EnvFile(id = "f4", project = "ZZ", environment = "android", entries = values)
        val madeFile = com.arkhins.akashic.dev.FirebaseConfig.androidFile(bare)!!
        assertEquals(true, com.arkhins.akashic.dev.FirebaseConfig.isGoogleServices(madeFile))
        val back = com.arkhins.akashic.dev.FirebaseConfig.parseGoogleServices(madeFile).associate { it.key to it.value }
        assertEquals("zz-test", back["projectId"]); assertEquals("123", back["messagingSenderId"]); assertEquals("ZZkey", back["apiKey"])
        assertEquals("1:123:android:bb", back["appId.com.zz.app.beta"])
        assertEquals(listOf("f4"), gs.sources(listOf(plain, bare), "").map { it.id })
        assertNull(com.arkhins.akashic.dev.FirebaseConfig.androidFile(bare.copy(entries = values.filter { it.key != "apiKey" })))
    }

    @Test fun findsTheFileAndItsSiblings() {
        val found = KeystoreSecrets.find(set(Vault.b64(jks))).single()
        assertEquals("ANDROID_KEYSTORE_BASE64", found.fileKey)
        assertEquals("ANDROID_KEYSTORE_PASSWORD", found.storePasswordKey)
        assertEquals("ANDROID_KEY_ALIAS", found.aliasKey)
        assertEquals("ANDROID_KEY_PASSWORD", found.keyPasswordKey)
        assertEquals("JKS", keystoreFormatOf(found.bytes))
    }

    @Test fun matchesASavedKeystoreEvenWithLineBreaks() {
        val b64 = Vault.b64(jks)
        val wrapped = b64.chunked(76).joinToString("\n")
        val found = KeystoreSecrets.find(set(wrapped)).single()
        val ks = KeystoreItem(id = "k1", name = "ZZ Test key", fileName = "zz.jks", format = "JKS", file = b64, storePassword = "storepass1", aliases = emptyList())
        assertEquals("k1", KeystoreSecrets.match(found, listOf(ks))?.id)
        assertNull(KeystoreSecrets.match(found, listOf(ks.copy(file = Vault.b64(byteArrayOf(1, 2, 3))))))
    }

    @Test fun fillsFromASavedKeystore() {
        val other = KeystoreMaker.make(NewKeystore("PKCS12", "release", "otherpass", "", KeyType.EC_256, 25, "ZZ Test"), now)
        val opened = KeystoreReader.read(other, "otherpass") as KeystoreRead.Opened
        val ks = KeystoreItem(id = "k2", name = "ZZ Other", fileName = "o.p12", format = "PKCS12", file = Vault.b64(other), storePassword = "otherpass", aliases = opened.aliases)
        val entries = set(Vault.b64(jks))
        val filled = KeystoreSecrets.fill(entries, KeystoreSecrets.find(entries).single(), ks).associate { it.key to it.value }
        assertEquals(Vault.b64(other), filled["ANDROID_KEYSTORE_BASE64"])
        assertEquals("otherpass", filled["ANDROID_KEYSTORE_PASSWORD"])
        assertEquals("release", filled["ANDROID_KEY_ALIAS"])
        assertEquals("otherpass", filled["ANDROID_KEY_PASSWORD"])
        assertEquals("x", filled["OTHER"])
    }

    @Test fun fillsTheChosenKey() {
        val ks = KeystoreItem(id = "k3", name = "ZZ Two keys", fileName = "two.p12", format = "PKCS12", file = Vault.b64(jks), storePassword = "storepass1", aliases = listOf(
            com.arkhins.akashic.vault.KeystoreAlias("upload", true),
            com.arkhins.akashic.vault.KeystoreAlias("release", true, keyPassword = "relpass"),
        ))
        val entries = set(Vault.b64(jks))
        val secret = KeystoreSecrets.find(entries).single()
        val first = KeystoreSecrets.fill(entries, secret, ks).associate { it.key to it.value }
        assertEquals("upload", first["ANDROID_KEY_ALIAS"]); assertEquals("storepass1", first["ANDROID_KEY_PASSWORD"])
        val chosen = KeystoreSecrets.fill(entries, secret, ks, "release").associate { it.key to it.value }
        assertEquals("release", chosen["ANDROID_KEY_ALIAS"]); assertEquals("relpass", chosen["ANDROID_KEY_PASSWORD"])
    }

    @Test fun envKeepsJsonAndPemOnSeveralLines() {
        val text = """
            A=1
            GOOGLE_SERVICES_JSON={
              "project_info": { "project_id": "zz-test", "note": "a } inside" },
              "client": [1, 2]
            }
            KEY=-----BEGIN PRIVATE KEY-----
            MIIBVQIBADANBg
            -----END PRIVATE KEY-----
            B=2
        """.trimIndent()
        val e = EnvParser.parse(text).entries.associate { it.key to it.value }
        assertEquals(listOf("A", "GOOGLE_SERVICES_JSON", "KEY", "B"), EnvParser.parse(text).entries.map { it.key })
        assertEquals(4, e.getValue("GOOGLE_SERVICES_JSON").lines().size)
        assertEquals("-----BEGIN PRIVATE KEY-----\nMIIBVQIBADANBg\n-----END PRIVATE KEY-----", e["KEY"])
        assertEquals("2", e["B"])
        // And back: formatting then parsing keeps the multi-line values.
        assertEquals(e, EnvParser.parse(EnvParser.format(EnvParser.parse(text).entries)).entries.associate { it.key to it.value })
    }
}
