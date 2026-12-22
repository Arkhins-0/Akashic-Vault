package com.arkhins.akashic

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.arkhins.akashic.engine.Api
import com.arkhins.akashic.platform.Biometrics
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.Platform
import com.arkhins.akashic.platform.QrResult
import com.arkhins.akashic.platform.SecureClipboard
import com.arkhins.akashic.ui.AppState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What the Windows app asks the engine for: forms to add and change items, the bin, settings and the family
 * tree. The vault lives in memory and nothing goes out; everyone and everything here is made up.
 */
class EngineTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private class FakePlatform : Platform {
        override val files: FileStore = MemoryStore()
        override val http: com.arkhins.akashic.sync.Http? = null
        override val ghCli: (suspend () -> com.arkhins.akashic.sync.CliToken)? = null
        override val name = "PC"
        override val notify: ((Int, String, String, String) -> Unit)? = null
        override val hourly: ((Boolean) -> Unit)? = null
        override val deviceBox: com.arkhins.akashic.platform.DeviceBox? = null
        override val backgroundSwitches: (() -> List<com.arkhins.akashic.platform.BackgroundSwitch>)? = null
        override val autofill: com.arkhins.akashic.platform.AutofillSwitch? = null
        override val debugBuild = false
        var copied: String? = null
        override val clipboard = object : SecureClipboard { override fun copySecret(text: String, clearAfterMillis: Long) { copied = text } }
        override val biometrics: Biometrics? = null
        override val qrScanner: (@Composable (onResult: (String) -> Unit, onClose: () -> Unit) -> Unit)? = null
        override val scanScreen: (suspend () -> String?)? = null
        override fun qrGrid(text: String): List<BooleanArray>? = null
        override fun pickQrImage(onResult: (QrResult) -> Unit) {}
        override fun pickTextFile(onResult: (String?) -> Unit) {}
        override fun saveTextFile(suggestedName: String, text: String, onResult: (Boolean) -> Unit) {}
        override fun pickFile(onResult: (com.arkhins.akashic.platform.PickedFile?) -> Unit) {}
        override fun saveFile(suggestedName: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {}
        override val dynamicColors: (@Composable (dark: Boolean) -> ColorScheme)? = null
    }

    private val password = "zz test password 1"

    private fun open(): Api {
        val api = Api(AppState(FakePlatform()))
        // A new vault answers with its recovery code.
        assertTrue(api.ask("create", "password" to password).jsonPrimitive.content.length >= 8)
        return api
    }

    private fun Api.ask(m: String, vararg p: Pair<String, Any?>): JsonElement = runBlocking { call(m, obj(*p)) }

    private fun obj(vararg p: Pair<String, Any?>): JsonObject = buildJsonObject {
        for ((k, v) in p) when (v) {
            is String -> put(k, v)
            is Boolean -> put(k, v)
            is Int -> put(k, v)
            is JsonElement -> put(k, v)
            is List<*> -> put(k, buildJsonArray { v.forEach { add(JsonPrimitive(it as String)) } })
            else -> error("Can't send $v")
        }
    }

    private fun Api.save(kind: String, id: String = "", vararg v: Pair<String, Any?>): String = ask("save", "kind" to kind, "id" to id, "v" to obj(*v)).jsonPrimitive.content
    private fun Api.rows(kind: String): List<JsonObject> = ask("list", "kind" to kind).jsonArray.map { it.jsonObject }
    private fun Api.fields(kind: String, id: String = ""): Map<String, JsonObject> =
        ask("form", "kind" to kind, "id" to id).jsonObject["fields"]!!.jsonArray.associate { it.jsonObject.s("k") to it.jsonObject }
    private fun JsonObject.s(k: String): String = (this[k] as? JsonPrimitive)?.content.orEmpty()
    private fun whyNot(block: () -> Unit): String = assertFailsWith<Exception> { block() }.message.orEmpty()

    @Test fun everyKindHasAFormToFillIn() {
        val api = open()
        for (kind in listOf("codes", "logins", "cards", "banks", "upi", "passcodes", "contacts", "ids", "vehicles", "projects", "sets", "keys", "keystores")) {
            val form = api.ask("form", "kind" to kind, "id" to "").jsonObject
            assertTrue(form["new"]!!.jsonPrimitive.boolean, kind)
            assertTrue(form.s("title").startsWith("New "), kind)
            val fields = form["fields"]!!.jsonArray
            assertTrue(fields.size >= 2, kind)
            for (f in fields) assertTrue(f.jsonObject.s("label").isNotBlank() && f.jsonObject.s("type").isNotBlank(), kind)
        }
        assertTrue("Nothing to fill in" in whyNot { api.ask("form", "kind" to "nope", "id" to "") })
    }

    @Test fun aPasswordIsAddedChangedBinnedAndBroughtBack() {
        val api = open()
        val id = api.save("logins", "", "name" to "ZZ Mail", "url" to "mail.example.com", "username" to "you@example.com", "password" to " zz pass 1 ", "notes" to "ZZ note")
        assertEquals(listOf("ZZ Mail"), api.rows("logins").map { it.s("title") })
        // The form opens with what was saved; a password keeps its spaces.
        val f = api.fields("logins", id)
        assertEquals("you@example.com", f["username"]!!.s("value"))
        assertEquals(" zz pass 1 ", f["password"]!!.s("value"))
        assertEquals("secret", f["password"]!!.s("type"))

        assertEquals(id, api.save("logins", id, "name" to "ZZ Mail two", "url" to "mail.example.com", "username" to "you@example.com", "password" to "zz pass 2"))
        assertEquals(listOf("ZZ Mail two"), api.rows("logins").map { it.s("title") })
        assertEquals("zz pass 2", api.ask("reveal", "kind" to "logins", "id" to id, "k" to "password").jsonPrimitive.content)

        assertEquals(1, api.ask("delete", "kind" to "logins", "ids" to listOf(id)).jsonPrimitive.int)
        assertTrue(api.rows("logins").isEmpty())
        val bin = api.ask("bin").jsonArray
        assertEquals(1, bin.size)
        api.ask("restore", "ids" to listOf(bin[0].jsonObject.s("id")))
        assertEquals(listOf("ZZ Mail two"), api.rows("logins").map { it.s("title") })
        assertTrue(api.ask("bin").jsonArray.isEmpty())

        // Gone for good from the bin.
        api.ask("delete", "kind" to "logins", "ids" to listOf(id))
        api.ask("binEmpty")
        assertTrue(api.ask("bin").jsonArray.isEmpty())
        assertTrue(api.rows("logins").isEmpty())
        assertTrue("isn't in the vault any more" in whyNot { api.ask("form", "kind" to "logins", "id" to id) })
    }

    @Test fun eachKindSavesAndOpensAgain() {
        val api = open()
        val card = api.save("cards", "", "name" to "ZZ Travel", "bank" to "Example Bank", "number" to "4111 1111 1111 1111", "holder" to "Sam Rivera", "expiry" to "08/29")
        assertEquals("08/29", api.fields("cards", card)["expiry"]!!.s("value"))
        assertEquals("4111111111111111", api.fields("cards", card)["number"]!!.s("value"))
        assertTrue("Write it like 08/29" in whyNot { api.save("cards", "", "name" to "ZZ Bad", "expiry" to "soon") })
        assertTrue("no month 13" in whyNot { api.save("cards", "", "name" to "ZZ Bad", "expiry" to "13/29") })
        assertTrue("a name, a bank or its number" in whyNot { api.save("cards", "") })

        api.save("banks", "", "name" to "ZZ Savings", "bank" to "Example Bank", "number" to "0001 2345", "ifsc" to "exmp0000001")
        api.save("upi", "", "app" to "ZZ Pay", "upiIds" to buildJsonArray { add(obj("address" to "sam@zzpay", "bank" to "Example Bank", "pin" to "")) })
        api.save("passcodes", "", "app" to "ZZ Door", "codes" to buildJsonArray { add(obj("label" to "Front", "code" to "0000")) })
        assertTrue("which app" in whyNot { api.save("passcodes", "") })

        // A birthday with no year is a birthday.
        val friend = api.save("contacts", "", "first" to "Sam", "last" to "Rivera", "birthday" to "20 Dec")
        assertTrue(api.fields("contacts", friend)["birthday"]!!.s("value").startsWith("20 Dec"))
        assertTrue("isn't a date" in whyNot { api.save("contacts", "", "first" to "ZZ", "birthday" to "someday") })

        val idDoc = api.save("ids", "", "number" to "ZZ-0001", "name" to "Sam Rivera", "dob" to "20/12/1995", "validTill" to "2030-01-31")
        assertEquals("20 Dec 1995", api.fields("ids", idDoc)["dob"]!!.s("value"))
        assertEquals("31 Jan 2030", api.fields("ids", idDoc)["validTill"]!!.s("value"))
        assertTrue("Valid till isn't a date" in whyNot { api.save("ids", "", "number" to "ZZ-2", "validTill" to "next year") })

        api.save("vehicles", "", "number" to "zz 00 aa 0000", "maker" to "ZZ Motors", "model" to "One", "insuredTill" to "1 Jan 2028")
        assertEquals(1, api.rows("vehicles").size)

        val project = api.save("projects", "", "name" to "zz-site")
        assertEquals(listOf("zz-site"), api.rows("projects").map { it.s("title") })
        assertTrue("Give the project a name" in whyNot { api.save("projects", "") })

        val set = api.save("sets", "", "project" to "zz-site", "environment" to "production", "values" to "ZZ_ONE=1\nZZ_TWO=two words\n")
        assertTrue("ZZ_TWO" in api.fields("sets", set)["values"]!!.s("value"))
        api.save("sets", set, "project" to "zz-site", "environment" to "production", "values" to "ZZ_ONE=1\n")
        assertFalse("ZZ_TWO" in api.fields("sets", set)["values"]!!.s("value"))

        val key = api.save("keys", "", "name" to "ZZ Key", "service" to "Example", "key" to "zz_live_0000", "expiresAt" to "1 Mar 2027")
        assertEquals("1 Mar 2027", api.fields("keys", key)["expiresAt"]!!.s("value"))
        assertTrue("Paste the key" in whyNot { api.save("keys", "", "name" to "ZZ Key") })

        val code = api.save("codes", "", "issuer" to "ZZ Service", "account" to "you@example.com", "secret" to "JBSWY3DPEHPK3PXP")
        assertEquals("ZZ Service", api.fields("codes", code)["issuer"]!!.s("value"))
        assertTrue("A to Z" in whyNot { api.save("codes", "", "issuer" to "ZZ", "secret" to "not a key!") })
        assertTrue("already in the vault" in whyNot { api.save("codes", "", "issuer" to "ZZ Service", "account" to "you@example.com", "secret" to "JBSWY3DPEHPK3PXP") })

        assertTrue("Pick the keystore file" in whyNot { api.save("keystores", "") })

        // A project goes with its sets; all of it can be counted.
        assertEquals(1, api.ask("delete", "kind" to "projects", "ids" to listOf(project)).jsonPrimitive.int)
        assertTrue(api.rows("projects").isEmpty())
        assertTrue(api.ask("counts").jsonObject.isNotEmpty())
    }

    @Test fun settingsChangeAndStay() {
        val api = open()
        val s = api.ask("settings").jsonObject
        assertEquals(12, s["themes"]!!.jsonArray.size)
        assertTrue(s["themes"]!!.jsonArray[0].jsonObject.s("dark").startsWith("#"))
        assertTrue(s["autoLockChoices"]!!.jsonArray.size >= 4)
        api.ask("setSettings", "theme" to "OCEAN", "dark" to "LIGHT", "oled" to true, "autoLock" to 300, "clipboard" to 60)
        val t = api.ask("settings").jsonObject
        assertEquals("OCEAN", t.s("theme"))
        assertEquals("LIGHT", t.s("dark"))
        assertTrue(t["oled"]!!.jsonPrimitive.boolean)
        assertEquals(300, t["autoLock"]!!.jsonPrimitive.int)
        assertEquals(60, t["clipboard"]!!.jsonPrimitive.int)
        // A choice that isn't offered changes nothing.
        api.ask("setSettings", "autoLock" to 7, "theme" to "NOPE")
        assertEquals(300, api.ask("settings").jsonObject["autoLock"]!!.jsonPrimitive.int)
        assertEquals("OCEAN", api.ask("settings").jsonObject.s("theme"))

        // No account on this device: nothing to sync with.
        val sync = api.ask("sync").jsonObject
        assertTrue(sync.s("account") in listOf("none", "out"))
        assertFalse(sync["signedIn"]!!.jsonPrimitive.boolean)
        assertTrue(api.ask("changelog").jsonArray.isNotEmpty())
    }

    @Test fun theMasterPasswordChanges() {
        val api = open()
        assertTrue("At least 8" in whyNot { api.ask("changePassword", "current" to password, "next" to "short") })
        assertTrue("isn't the current password" in whyNot { api.ask("changePassword", "current" to "zz wrong one", "next" to "zz test password 2") })
        assertTrue(api.ask("changePassword", "current" to password, "next" to "zz test password 2").jsonPrimitive.boolean)
        api.ask("lock")
        assertFalse(api.ask("unlock", "password" to password).jsonPrimitive.boolean)
        assertTrue(api.ask("unlock", "password" to "zz test password 2").jsonPrimitive.boolean)
        assertTrue("isn't the password" in whyNot { api.ask("newRecoveryCode", "password" to "zz wrong one") })
        assertTrue(api.ask("newRecoveryCode", "password" to "zz test password 2").jsonPrimitive.content.length >= 8)
    }

    @Test fun aFamilyGrowsOnTheMap() {
        val api = open()
        assertTrue(api.ask("family").jsonObject["empty"]!!.jsonPrimitive.boolean)
        fun add(how: String, base: String, name: String, gender: String, vararg more: Pair<String, Any?>) =
            api.ask("personAdd", "how" to how, "base" to base, "name" to name, "gender" to gender, *more).jsonPrimitive.content
        val me = add("ALONE", "", "ZZ Kala", "f")
        val father = add("PARENT", me, "ZZ Ravi", "m", "born" to "1968")
        val mother = add("SPOUSE", father, "ZZ Meena", "f")
        val sister = add("SIBLING", me, "ZZ Anu", "f")
        val husband = add("SPOUSE", sister, "ZZ Ganesh", "m")
        val son = add("CHILD", sister, "ZZ Hari", "m", "otherParent" to husband)

        val map = api.ask("family").jsonObject
        val nodes = map["nodes"]!!.jsonArray.map { it.jsonObject }
        assertEquals(setOf(me, father, mother, sister, husband, son), nodes.map { it.s("id") }.toSet())
        assertEquals(me, map.s("me"))
        assertTrue(map["w"]!!.jsonPrimitive.double > 0 && map["h"]!!.jsonPrimitive.double > 0)
        assertTrue(map.s("grey").startsWith("M"))
        // Nobody stands on anybody.
        assertEquals(nodes.size, nodes.map { it.s("x") to it.s("y") }.toSet().size)
        // Parents above their children.
        fun y(id: String) = nodes.first { it.s("id") == id }["y"]!!.jsonPrimitive.double
        assertTrue(y(father) < y(me) && y(sister) < y(son))

        val page = api.ask("person", "id" to father).jsonObject
        assertEquals("ZZ Ravi", page.s("name"))
        assertEquals("1968", page.s("born"))
        assertEquals(listOf(mother), page["spouses"]!!.jsonArray.map { it.jsonObject.s("id") })
        assertTrue(page.s("rel").isNotBlank())

        api.ask("personSave", "id" to father, "name" to "ZZ Ravi K", "gender" to "m", "born" to "14 Aug 1968", "notes" to "ZZ note")
        assertEquals("14 Aug 1968", api.ask("person", "id" to father).jsonObject.s("born"))
        assertTrue("isn't a date" in whyNot { api.ask("personSave", "id" to father, "name" to "ZZ Ravi K", "gender" to "m", "born" to "long ago") })
        assertEquals("ZZ Ravi K", api.ask("person", "id" to father).jsonObject.s("name"))

        // Two people already in the tree: found by name, close family is said before they're married.
        val found = api.ask("personFind", "q" to "zz", "of" to son).jsonArray.map { it.jsonObject }
        assertTrue(found.none { it.s("id") == son })
        assertTrue(api.ask("personClose", "a" to son, "b" to sister).jsonPrimitive.content.isNotBlank())
        assertEquals("", api.ask("personClose", "a" to husband, "b" to mother).jsonPrimitive.content)

        // Living apart, then undone.
        api.ask("personMarriage", "a" to father, "b" to mother, "state" to "div", "since" to "1990", "until" to "2010")
        assertEquals("div", api.ask("person", "id" to father).jsonObject["spouses"]!!.jsonArray[0].jsonObject.s("state"))
        assertTrue(api.ask("family").jsonObject["marks"]!!.jsonArray.isNotEmpty())
        assertTrue(api.ask("familyUndo").jsonPrimitive.boolean)
        assertEquals("", api.ask("person", "id" to father).jsonObject["spouses"]!!.jsonArray[0].jsonObject.s("state"))
        assertFalse(api.ask("familyUndo").jsonPrimitive.boolean)

        // Taken out, and put back.
        api.ask("personRemove", "id" to son)
        assertEquals(5, api.ask("family").jsonObject["nodes"]!!.jsonArray.size)
        api.ask("familyUndo")
        assertEquals(6, api.ask("family").jsonObject["nodes"]!!.jsonArray.size)
        assertTrue("No such way" in whyNot { api.ask("personAdd", "how" to "COUSIN", "base" to me, "name" to "ZZ") })
        // Trees are merged into yours, never yours into another; a refusal changes nothing.
        assertTrue("Your own tree stays" in whyNot { api.ask("treeMerge", "tree" to "", "into" to me) })
        assertTrue("isn't there any more" in whyNot { api.ask("treeMerge", "tree" to "zz-nobody", "into" to "") })
        assertEquals(6, api.ask("family").jsonObject["nodes"]!!.jsonArray.size)

        // Her mother's own family as a tree beside hers, with a grandfather in it; then the two made one again.
        fun labels() = api.ask("family").jsonObject["labels"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf(""), labels().map { it.s("tree") })
        val there = api.ask("treeStart", "id" to mother).jsonPrimitive.content
        val grandpa = add("PARENT", there, "ZZ Mohan", "m")
        assertEquals(listOf("", there), labels().map { it.s("tree") })
        assertEquals(8, api.ask("family").jsonObject["nodes"]!!.jsonArray.size)
        api.ask("treeMerge", "tree" to there, "into" to "")
        assertEquals(listOf(""), labels().map { it.s("tree") })
        val one = api.ask("family").jsonObject["nodes"]!!.jsonArray.map { it.jsonObject }
        assertEquals(setOf(me, father, mother, sister, husband, son, grandpa), one.map { it.s("id") }.toSet())
        assertTrue(one.all { it.s("tree").isEmpty() })
        assertEquals(1, api.ask("person", "id" to mother).jsonObject["parents"]!!.jsonPrimitive.int)
        // Undone: two trees again.
        assertTrue(api.ask("familyUndo").jsonPrimitive.boolean)
        assertEquals(listOf("", there), labels().map { it.s("tree") })

        // A tree given a name and a colour of its own; a blank name is the app's own again.
        fun grounds() = api.ask("family").jsonObject["grounds"]!!.jsonArray.map { it.jsonObject }.associateBy { it.s("tree") }
        fun JsonObject.n(k: String) = this[k]!!.jsonPrimitive.double
        fun label() = labels().first { it.s("tree") == there }
        val auto = label().s("name")
        api.ask("treeLook", "tree" to there, "name" to "  ZZ Hill house  ")
        api.ask("treeLook", "tree" to there, "tint" to "LOGIN")
        assertEquals("ZZ Hill house", label().s("name"))
        assertEquals("LOGIN", label().s("tint"))
        assertEquals(label().s("colour"), grounds().getValue(there).s("colour"))
        assertTrue(api.ask("family").jsonObject["palette"]!!.jsonArray.any { it.jsonObject.s("tint") == "LOGIN" && it.jsonObject.s("colour") == label().s("colour") })
        assertTrue("No such colour" in whyNot { api.ask("treeLook", "tree" to there, "tint" to "ZZ") })
        assertTrue("isn't on the map" in whyNot { api.ask("treeLook", "tree" to "zz-nobody", "name" to "ZZ") })
        api.ask("treeLook", "tree" to there, "name" to "")
        assertEquals(auto, label().s("name"))
        assertEquals("LOGIN", label().s("tint"))

        // Dragged under yours: it stands there, and yours stays. A nudge is no move.
        val was = grounds()
        val dx = was.getValue("").n("x") - was.getValue(there).n("x")
        val dy = was.getValue("").n("y") + was.getValue("").n("h") + 60 - was.getValue(there).n("y")
        assertTrue(api.ask("treePlace", "tree" to there, "dx" to JsonPrimitive(dx), "dy" to JsonPrimitive(dy)).jsonPrimitive.boolean)
        val now = grounds()
        assertEquals(now.getValue("").n("x"), now.getValue(there).n("x"), 0.2)
        assertEquals(now.getValue("").n("y") + now.getValue("").n("h") + 60, now.getValue(there).n("y"), 0.2)
        assertEquals(was.getValue("").n("w"), now.getValue("").n("w"), 0.2)
        assertFalse(api.ask("treePlace", "tree" to there, "dx" to 1, "dy" to 1).jsonPrimitive.boolean)
        // Dropped onto yours: it lands beside it, never on it.
        api.ask("treePlace", "tree" to there, "dx" to 20, "dy" to JsonPrimitive(-(now.getValue("").n("h") + 60)))
        val apart = grounds()
        val a = apart.getValue(""); val b = apart.getValue(there)
        assertTrue(a.n("x") + a.n("w") <= b.n("x") || b.n("x") + b.n("w") <= a.n("x") || a.n("y") + a.n("h") <= b.n("y") || b.n("y") + b.n("h") <= a.n("y"))
        // Tidied to a wide window: side by side again, on one line.
        api.ask("treeTidy", "across" to 6)
        val tidy = grounds()
        assertEquals(tidy.getValue("").n("y"), tidy.getValue(there).n("y"), 0.2)
        assertTrue(tidy.getValue(there).n("x") >= tidy.getValue("").n("x") + tidy.getValue("").n("w"))
        // Merged away: its look goes with it the next time the looks are written, and the map still draws.
        api.ask("treeMerge", "tree" to there, "into" to "")
        assertEquals(listOf(""), grounds().keys.toList())
    }
}
