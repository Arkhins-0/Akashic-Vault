package com.arkhins.akashic.engine

import com.arkhins.akashic.dev.EnvParser
import com.arkhins.akashic.otp.BackupCode
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.ProjectItem

/**
 * Fills an empty test vault with made-up ZZ items so the Windows face can be looked at.
 * Only for a run with --data (a test folder), never the real vault, and never over items already there.
 */
internal object EngineDemo {
    fun fill(state: AppState): Boolean {
        check(!System.getProperty("akashic.data").isNullOrBlank()) { "Demo items only go into a test folder (--data)" }
        val v = state.vault
        check(v.unlocked.value) { "Unlock the test vault first" }
        check(v.entries.value.isEmpty() && v.logins.value.isEmpty() && v.projects.value.isEmpty()) { "This vault already has items" }
        v.add(listOf(
            OtpDraft("ZZ GitHub", "sam@example.com", "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"),
            OtpDraft("ZZ Google", "you@example.com", "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"),
            OtpDraft("ZZ Cloudflare", "team@example.com", "MFRGGZDFMZTWQ2LKNNWG23TPOBYXE43U"),
            OtpDraft("ZZ Discord", "sam@example.com", "ONSWG4TFORSXG5DJN5XGC3LFMVXGC3LF"),
            OtpDraft("ZZ Vercel", "sam@example.com", "KRUGS4ZANFZSAYJAORSXG5BAONSWG4TF"),
        ))
        v.entries.value.firstOrNull { it.issuer == "ZZ GitHub" }?.let { g ->
            v.update(g.copy(backupCodes = (1..10).map { BackupCode("zz1b2-c3d4$it", usedAt = if (it <= 3) 1L else 0L) }))
        }
        v.saveLogin(LoginItem(name = "ZZ Example Bank", url = "https://bank.example.com", username = "sam.rivera", password = "x8#Lq2!vRt9@pZ"))
        v.saveLogin(LoginItem(name = "ZZ Mail", url = "https://mail.example.com", username = "you@example.com", password = "hunter2hunter2"))
        v.saveLogin(LoginItem(name = "ZZ Forum", url = "https://forum.example.com", username = "sam", password = "hunter2hunter2"))
        val p = v.saveProject(ProjectItem(name = "zz-demo-app", repo = "sam/zz-demo-app"))
        fun e(k: String, value: String, secret: Boolean = true) = EnvEntry(k, value, secret = secret)
        v.saveEnv(EnvFile(project = "zz-demo-app", environment = "dev", projectId = p.id,
            entries = EnvParser.parse("DATABASE_URL=postgres://localhost/zz\nAPI_KEY=zz-test-123\nAPP_NAME=zz-demo").entries))
        v.saveEnv(EnvFile(project = "zz-demo-app", environment = "prod", projectId = p.id,
            entries = EnvParser.parse("DATABASE_URL=postgres://prod.example.com/zz\nAPI_KEY=zz-test-123").entries))
        v.saveEnv(EnvFile(project = "sam/zz-demo-app", environment = "repository", kind = "github", projectId = p.id,
            entries = listOf(e("API_KEY", "zz-live-999"), e("JAVA_VERSION", "17", secret = false))))
        v.saveEnv(EnvFile(project = "zz-demo-web", environment = "", kind = "vercel", projectId = p.id,
            entries = listOf(e("DATABASE_URL", "postgres://prod.example.com/zz"), e("APP_NAME", "zz-demo", secret = false))))
        v.saveApiKey(ApiKeyItem(name = "ZZ Example API", service = "Example", key = "zz-key-1234567890", envName = "EXAMPLE_API_KEY", projectId = p.id))
        return true
    }
}
