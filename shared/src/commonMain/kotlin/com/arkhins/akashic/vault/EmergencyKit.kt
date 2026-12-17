package com.arkhins.akashic.vault

/**
 * The emergency sheet: one page to print and keep with one's papers, with the recovery code and the way back
 * into the vault. It is the only place the app writes the code out in full, and only when asked.
 */
object EmergencyKit {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** The sheet as a web page that prints on one A4 or Letter side. [account] is the sync account's email, or "". */
    fun page(code: String, madeOn: String, account: String): String {
        val groups = RecoveryCode.normalize(code).chunked(5)
        return """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>Akashic Vault emergency sheet</title>
<style>
  @page { margin: 18mm; }
  * { box-sizing: border-box; }
  body { font: 15px/1.5 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; color: #111827; background: #fff; margin: 0; padding: 28px; }
  main { max-width: 640px; margin: 0 auto; }
  header { display: flex; align-items: baseline; justify-content: space-between; border-bottom: 2px solid #111827; padding-bottom: 10px; }
  h1 { font-size: 24px; margin: 0; letter-spacing: -0.4px; }
  .date { color: #6b7280; font-size: 13px; }
  h2 { font-size: 12px; text-transform: uppercase; letter-spacing: 1.2px; color: #6b7280; margin: 26px 0 8px; }
  .code { display: flex; flex-wrap: wrap; gap: 10px; border: 2px solid #14b8a6; border-radius: 14px; padding: 18px; }
  .code span { font: 700 22px/1 ui-monospace, "Cascadia Mono", Consolas, Menlo, monospace; letter-spacing: 2px; }
  ol { margin: 0; padding-left: 22px; }
  li { margin: 6px 0; }
  .line { display: flex; gap: 10px; align-items: baseline; margin: 14px 0; }
  .line b { white-space: nowrap; font-weight: 600; }
  .line i { flex: 1; border-bottom: 1px solid #9ca3af; min-height: 22px; font-style: normal; padding-left: 6px; }
  .note { margin-top: 26px; padding: 12px 14px; border-radius: 12px; background: #fef3c7; font-size: 13.5px; }
  button { font: inherit; padding: 10px 18px; border-radius: 999px; border: 0; background: #111827; color: #fff; margin-top: 22px; cursor: pointer; }
  @media print { button { display: none; } body { padding: 0; } }
</style></head>
<body><main>
<header><h1>Akashic Vault emergency sheet</h1><span class="date">${esc(madeOn)}</span></header>

<h2>Recovery code</h2>
<div class="code">${groups.joinToString("") { "<span>${esc(it)}</span>" }}</div>

<h2>To get back in</h2>
<ol>
  <li>Open Akashic Vault. On a new device, get it from <b>akashic.arkhins.com</b>, then sign in to the account below or choose <b>Restore from a backup file</b>.</li>
  <li>Where it asks for the master password, tap <b>Forgot it?</b> (for a backup file, type the code in place of the password).</li>
  <li>Type the recovery code and choose a new master password.</li>
</ol>

<h2>Where the vault is</h2>
<div class="line"><b>Sync account</b><i>${esc(account)}</i></div>
<div class="line"><b>Backup file kept at</b><i></i></div>
<div class="line"><b>Device it is on</b><i></i></div>

<div class="note">The code opens the vault wherever a copy of it is: on the device, in a backup file, or under the sync account. It replaces none of them, and it stops working when a new code is made. Keep this page where only people you trust can reach it.</div>
<button onclick="print()">Print</button>
</main></body></html>
"""
    }
}
