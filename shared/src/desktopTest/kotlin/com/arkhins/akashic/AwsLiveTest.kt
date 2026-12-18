package com.arkhins.akashic

import com.arkhins.akashic.sync.AwsCatalog
import com.arkhins.akashic.sync.AwsClient
import com.arkhins.akashic.sync.AwsPaste
import com.arkhins.akashic.sync.JvmHttp
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test

/**
 * The app's own AWS code against a real account, read-only. Runs only when a key file sits at the
 * repo root (aws.txt, never committed); prints each list's count or AWS's error code, never a value.
 */
class AwsLiveTest {
    @Test fun surveyARealAccount() {
        val file = File("../aws.txt").takeIf { it.exists() } ?: return
        val key = AwsPaste.read(file.readText())?.key ?: error("aws.txt has no key the app can read")
        val client = AwsClient(JvmHttp)
        fun scrub(s: String) = s.replace(Regex("arn:[^\\s\"',]+"), "<arn>").replace(Regex("\\b\\d{12}\\b"), "<acct>").replace(Regex("\\bA[KS]IA[0-9A-Z]{16}\\b"), "<keyid>")
        runBlocking {
            for (region in listOf("ap-south-1", "us-east-1")) {
                val parts = client.survey(key, region)
                println("== $region")
                AwsCatalog.LISTS.forEach { l ->
                    val p = parts[l.id]
                    val line = when {
                        p == null -> "missing"
                        p.rows != null -> "${p.rows!!.size} found"
                        else -> (if (p.refused) "REFUSED " else "FAILED ") + scrub(p.why.orEmpty())
                    }
                    println("  ${l.id.padEnd(14)} $line")
                }
            }
        }
    }
}
