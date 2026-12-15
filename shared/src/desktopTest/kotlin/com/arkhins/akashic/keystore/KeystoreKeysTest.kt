package com.arkhins.akashic.keystore

import com.arkhins.akashic.dev.Checkup
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ProjectItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Several keys in one file: made together, added later, brought in from another copy, taken out. */
class KeystoreKeysTest {
    private val now = 1_800_000_000_000
    private val pw = "storepass1"

    private fun spec(alias: String, format: String = "JKS", keyPassword: String = "", more: List<String> = emptyList()) =
        NewKeystore(format, alias, pw, keyPassword, KeyType.EC_256, 25, "ZZ Test", moreAliases = more)

    private fun opened(bytes: ByteArray, keys: Map<String, String> = emptyMap()) = KeystoreReader.read(bytes, pw, keys) as KeystoreRead.Opened
    private fun prints(o: KeystoreRead.Opened) = o.aliases.associate { it.alias.lowercase() to it.cert!!.sha256 }

    /** [bytes] with one more key, as keytool -genkeypair on a computer would leave it. */
    private fun plus(bytes: ByteArray, alias: String, format: String = "JKS"): ByteArray =
        assertNotNull(KeystoreMaker.rebuild(format, pw, listOf(KeystoreSource(bytes, pw)), opened(bytes).aliases.map { KeepAlias(0, it.alias) }, listOf(spec(alias, format)), now))

    private fun merge(here: ByteArray, there: ByteArray, choices: Map<String, MergeChoice> = emptyMap()): KeystoreRead.Opened {
        val rows = compareKeys(opened(here).aliases, opened(there).aliases)
        val out = assertNotNull(KeystoreMaker.rebuild("JKS", pw, listOf(KeystoreSource(here, pw), KeystoreSource(there, pw)), mergePlan(rows, choices), emptyList(), now))
        return opened(out)
    }

    @Test fun severalKeysAtOnce() {
        listOf("JKS", "PKCS12").forEach { f ->
            val o = opened(KeystoreMaker.make(spec("upload", f, more = listOf("release", "beta")), now))
            assertEquals(setOf("upload", "release", "beta"), o.aliases.map { it.alias.lowercase() }.toSet(), f)
            assertTrue(o.needKeyPassword.isEmpty())
            assertEquals(3, o.aliases.map { it.cert!!.sha256 }.toSet().size, "three different keys in $f")
        }
    }

    @Test fun addingAKeyKeepsTheOthers() {
        val first = KeystoreMaker.make(spec("upload"), now)
        val more = opened(plus(first, "release"))
        assertEquals(prints(opened(first))["upload"], prints(more)["upload"])
        assertEquals(2, more.aliases.size)
    }

    /** Made on the computer, saved here, then a key added on the computer: bring in only the new one. */
    @Test fun newKeyFromTheComputer() {
        val saved = KeystoreMaker.make(spec("upload"), now)
        val computer = plus(saved, "release")
        val rows = compareKeys(opened(saved).aliases, opened(computer).aliases)
        assertEquals(mapOf("release" to KeyMatch.ONLY_THERE, "upload" to KeyMatch.SAME), rows.associate { it.name.lowercase() to it.match })
        val merged = merge(saved, computer)
        assertEquals(prints(opened(computer)), prints(merged))
    }

    /** A key added on each side: the merged file has both, and every key keeps its certificate. */
    @Test fun keysAddedOnBothSides() {
        val start = KeystoreMaker.make(spec("upload"), now)
        val here = plus(start, "beta")
        val computer = plus(start, "release")
        val rows = compareKeys(opened(here).aliases, opened(computer).aliases)
        assertEquals(mapOf("beta" to KeyMatch.ONLY_HERE, "release" to KeyMatch.ONLY_THERE, "upload" to KeyMatch.SAME), rows.associate { it.name.lowercase() to it.match })
        val merged = prints(merge(here, computer))
        assertEquals(prints(opened(here)) + prints(opened(computer)), merged)
        // Taking out the key only here leaves the computer's set of keys.
        assertEquals(prints(opened(computer)), prints(merge(here, computer, mapOf("beta" to MergeChoice.LEAVE_OUT))))
    }

    /** One name, two different keys: kept side by side by default, or the file's replaces the vault's. */
    @Test fun clashKeepsBothOrTakesTheFiles() {
        val start = KeystoreMaker.make(spec("upload"), now)
        val here = plus(start, "beta")
        val computer = plus(start, "beta")
        val rows = compareKeys(opened(here).aliases, opened(computer).aliases)
        assertEquals(KeyMatch.CLASH, rows.first { it.name.equals("beta", true) }.match)
        val both = prints(merge(here, computer))
        assertEquals(setOf("upload", "beta", "beta-2"), both.keys)
        assertEquals(prints(opened(here))["beta"], both["beta"])
        assertEquals(prints(opened(computer))["beta"], both["beta-2"])
        val theirs = prints(merge(here, computer, mapOf("beta" to MergeChoice.TAKE_THEIRS)))
        assertEquals(prints(opened(computer)), theirs)
    }

    @Test fun sameKeyUnderAnotherNameIsNotNew() {
        val here = KeystoreMaker.make(spec("upload"), now)
        val renamed = assertNotNull(KeystoreMaker.rebuild("JKS", pw, listOf(KeystoreSource(here, pw)), listOf(KeepAlias(0, "upload", "main")), emptyList(), now))
        val rows = compareKeys(opened(here).aliases, opened(renamed).aliases)
        assertEquals(listOf(KeyMatch.RENAMED), rows.map { it.match })
        assertTrue(choicesFor(KeyMatch.RENAMED).isEmpty())
    }

    @Test fun ownKeyPasswordIsKept() {
        val first = KeystoreMaker.make(spec("upload", keyPassword = "keypass99"), now)
        val out = assertNotNull(KeystoreMaker.rebuild("JKS", pw, listOf(KeystoreSource(first, pw, mapOf("upload" to "keypass99"))), listOf(KeepAlias(0, "upload")), listOf(spec("release")), now))
        assertEquals(listOf("upload"), opened(out).needKeyPassword)
        assertTrue(opened(out, mapOf("upload" to "keypass99")).needKeyPassword.isEmpty())
    }

    @Test fun twoKeysCantShareAName() {
        val first = KeystoreMaker.make(spec("upload"), now)
        assertNull(KeystoreMaker.rebuild("JKS", pw, listOf(KeystoreSource(first, pw)), listOf(KeepAlias(0, "upload")), listOf(spec("UPLOAD")), now))
        assertEquals("beta-3", freeAlias("beta", listOf("beta", "BETA-2")))
    }

    // ---- checkup ----

    private val project = ProjectItem(id = "p1", name = "ZZ Project", repos = listOf("zz-owner/zz-app", "zz-owner/zz-api"))
    private val firebase = EnvFile(id = "f1", project = "zz-project", environment = "android", kind = "firebase", projectId = "p1",
        entries = listOf(EnvEntry("packageName", "com.zz.app", secret = false)))

    @Test fun firebaseAndroidAppWithoutKeystore() {
        val found = Checkup.run(listOf(firebase), emptyList(), emptyList(), projects = listOf(project))
        assertTrue(found.any { it.id == "fbks:f1" })
        val ks = KeystoreItem(id = "k1", name = "ZZ key", fileName = "zz.jks", format = "JKS", file = "", storePassword = "", aliases = emptyList(), projectId = "p1", repo = "zz-owner/zz-app")
        assertTrue(Checkup.run(listOf(firebase), emptyList(), listOf(ks), projects = listOf(project)).none { it.id == "fbks:f1" })
    }

    @Test fun itemsOutsideAProjectOrApp() {
        val loose = ApiKeyItem(id = "a1", name = "ZZ key", key = "zz-value")
        val inProject = ApiKeyItem(id = "a2", name = "ZZ key 2", key = "zz-value-2", projectId = "p1")
        val found = Checkup.run(emptyList(), listOf(loose, inProject), emptyList(), projects = listOf(project)).map { it.id }
        assertTrue("noproj:a1" in found)
        assertTrue("noapp:a2" in found)
    }

    @Test fun unreachableSetIsAnError() {
        val gh = EnvFile(id = "g1", project = "zz-owner/zz-missing", environment = "", kind = "github", entries = emptyList())
        val found = Checkup.run(listOf(gh), emptyList(), emptyList(), unreachable = { "Not found." })
        assertTrue(found.any { it.id == "reach:g1" && it.level == com.arkhins.akashic.dev.Level.ERROR })
    }
}
