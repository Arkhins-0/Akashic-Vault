package com.arkhins.akashic

import com.arkhins.akashic.dev.EnvParser
import com.arkhins.akashic.logins.Csv
import com.arkhins.akashic.logins.GeneratorOptions
import com.arkhins.akashic.logins.LoginImport
import com.arkhins.akashic.logins.PasswordGenerator
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class EnvParserTest {
    private val sample = """
        # Database
        DATABASE_URL=postgres://user:pa ss@host:5432/db
        export API_KEY = "sk-live-123\n456"
        SINGLE='literal \n $ value'
        INLINE=abc # this is dropped
        HASH_IN_VALUE=abc#def
        EMPTY=
        MULTI="line one
        line two"
        bad line here
        DUP=first
        DUP=second
    """.trimIndent()

    @Test fun parsesDotenv() {
        val r = EnvParser.parse(sample)
        val m = r.entries.associate { it.key to it.value }
        assertEquals("postgres://user:pa ss@host:5432/db", m["DATABASE_URL"])
        assertEquals("Database", r.entries.first().comment)
        assertEquals("sk-live-123\n456", m["API_KEY"])
        assertEquals("literal \\n \$ value", m["SINGLE"])
        assertEquals("abc", m["INLINE"])
        assertEquals("abc#def", m["HASH_IN_VALUE"])
        assertEquals("", m["EMPTY"])
        assertEquals("line one\nline two", m["MULTI"])
        assertEquals("second", m["DUP"])
        assertEquals(listOf(10), r.skipped)
    }

    @Test fun roundTrips() {
        val first = EnvParser.parse(sample).entries
        val again = EnvParser.parse(EnvParser.format(first)).entries
        assertEquals(first, again)
    }

    @Test fun quotesOnlyWhenNeeded() {
        assertEquals("abc", EnvParser.quote("abc"))
        assertEquals("'a b'", EnvParser.quote("a b"))
        assertEquals("`it's\nhere`", EnvParser.quote("it's\nhere"))
        assertEquals("'{\n  \"a\": \"b\"\n}'", EnvParser.quote("{\n  \"a\": \"b\"\n}"))
        assertEquals("\"`it's`\\nx\"", EnvParser.quote("`it's`\nx"))
    }
}

class LoginTest {
    @Test fun generatorUsesEverySetAndLength() {
        repeat(200) {
            val p = PasswordGenerator.generate(GeneratorOptions(length = 16))
            assertEquals(16, p.length)
            assertTrue(p.any(Char::isLowerCase) && p.any(Char::isUpperCase) && p.any(Char::isDigit) && p.any { !it.isLetterOrDigit() })
            assertFalse(p.any { it in "0Oo1lI|" })
        }
        val digitsOnly = PasswordGenerator.generate(GeneratorOptions(length = 8, lower = false, upper = false, symbols = false))
        assertTrue(digitsOnly.all(Char::isDigit))
    }

    @Test fun csvQuotes() {
        val rows = Csv.parse("a,b,c\n\"x, y\",\"he said \"\"hi\"\"\",\"two\nlines\"\n")
        assertEquals(listOf("x, y", "he said \"hi\"", "two\nlines"), rows[1])
    }

    @Test fun chromeCsv() {
        val csv = "name,url,username,password,note\ngithub.com,https://github.com/login,arkhins,p@ss,\"my, note\"\n,https://x.io,,,\n"
        val r = assertIs<LoginImport.Result.Found>(LoginImport.read(csv))
        assertEquals("Chrome", r.source)
        assertEquals(1, r.logins.size)
        assertEquals("github.com", r.logins[0].host())
        assertEquals("my, note", r.logins[0].notes)
    }

    @Test fun bitwardenCsvSkipsNotesAndKeepsTotp() {
        val csv = "folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n" +
            ",,login,Vercel,,,0,https://vercel.com,me,secret,otpauth://totp/Vercel:me?secret=JBSWY3DP\n" +
            ",,note,Wifi,the password is x,,0,,,,\n"
        val r = assertIs<LoginImport.Result.Found>(LoginImport.read(csv))
        assertEquals("Bitwarden", r.source)
        assertEquals(1, r.logins.size)
        assertTrue(r.logins[0].totp.startsWith("otpauth://"))
    }

    @Test fun unknownColumns() {
        assertIs<LoginImport.Result.Problem>(LoginImport.read("a,b\n1,2\n"))
    }
}

class VaultStep2Test {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    @Test fun loginsAndEnvSurviveLockAndStayEncrypted() = runBlocking {
        val store = MemoryStore()
        val v = Vault(store)
        v.create("pw".toCharArray())
        val l = v.saveLogin(LoginItem(name = "GitHub", url = "https://github.com", username = "arkhins", password = "hunter2-very-secret"))
        assertTrue(l.id.isNotBlank())
        v.saveEnv(EnvFile(project = "akashic", environment = "prod", entries = listOf(EnvEntry("API_KEY", "sk-live-zzz"))))
        val (added, skipped) = v.addLogins(listOf(l.copy(id = ""), LoginItem(name = "Vercel", password = "x")))
        assertEquals(1, added); assertEquals(1, skipped)

        val disk = store.map[Vault.FILE]!!
        assertFalse(disk.contains("hunter2")); assertFalse(disk.contains("sk-live")); assertFalse(disk.contains("akashic\""))

        v.lock()
        val again = Vault(store)
        assertTrue(again.unlock("pw".toCharArray()))
        assertEquals(setOf("GitHub", "Vercel"), again.logins.value.map { it.name }.toSet())
        assertEquals("sk-live-zzz", again.envFiles.value.single().entries.single().value)

        again.delete(l.id)
        assertEquals(listOf("Vercel"), again.logins.value.map { it.name })
    }
}
