package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.DbBrowse
import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.family
import com.arkhins.akashic.dev.isoDate
import com.arkhins.akashic.dev.maskKey
import com.arkhins.akashic.sync.AwsAccount
import com.arkhins.akashic.sync.AwsCatalog
import com.arkhins.akashic.sync.AwsException
import com.arkhins.akashic.sync.AwsFiles
import com.arkhins.akashic.sync.AwsGroup
import com.arkhins.akashic.sync.AwsKey
import com.arkhins.akashic.sync.AwsList
import com.arkhins.akashic.sync.AwsNode
import com.arkhins.akashic.sync.AwsPart
import com.arkhins.akashic.sync.AwsPaste
import com.arkhins.akashic.sync.AwsRemote
import com.arkhins.akashic.sync.AwsRow
import com.arkhins.akashic.sync.AwsSign
import com.arkhins.akashic.sync.AwsValue
import com.arkhins.akashic.sync.CfVar
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.sinkAway
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlinx.coroutines.withTimeoutOrNull

/** AWS's own amber. */
internal val AWST = Tint.API

/** AWS's mark, from the logos the app carries. */
internal val AwsMark: ImageVector by lazy { Brands.of("AWS") ?: Icons.Rounded.Cloud }

/** The colour and picture each part of an account is known by. */
private val AwsGroup.tint: Tint
    get() = when (this) {
        AwsGroup.ACCOUNT -> Tint.LOGIN
        AwsGroup.KEYS -> Tint.API
        AwsGroup.APP -> Tint.ENV
        AwsGroup.STORAGE -> Tint.CLOUD
        AwsGroup.MAIL -> Tint.CODE
        AwsGroup.RUN -> Tint.KEYSTORE
        AwsGroup.DOMAINS -> Tint.RECOVERY
    }

private val AwsGroup.icon: ImageVector
    get() = when (this) {
        AwsGroup.ACCOUNT -> Icons.Rounded.Person
        AwsGroup.KEYS -> Icons.Rounded.Key
        AwsGroup.APP -> Icons.Rounded.Tune
        AwsGroup.STORAGE -> Icons.Rounded.Storage
        AwsGroup.MAIL -> Icons.Rounded.Mail
        AwsGroup.RUN -> Icons.Rounded.Terminal
        AwsGroup.DOMAINS -> Icons.Rounded.Language
    }

private val AwsList.icon: ImageVector
    get() = when (id) {
        "users" -> Icons.Rounded.Person
        "roles" -> Icons.Rounded.Badge
        "orgaccounts" -> Icons.Rounded.Business
        "mfa" -> Icons.Rounded.Shield
        "keypairs" -> Icons.Rounded.VpnKey
        "acm" -> Icons.Rounded.VerifiedUser
        "secrets", "kms" -> Icons.Rounded.Lock
        "params" -> Icons.Rounded.Tune
        "lambda" -> Icons.Rounded.Terminal
        "amplify" -> Icons.Rounded.Web
        "apprunner", "cloudfront" -> Icons.Rounded.Cloud
        "cognito" -> Icons.Rounded.AccountCircle
        "s3" -> Icons.Rounded.CloudQueue
        "rds", "ecr" -> Icons.Rounded.Storage
        "dynamo" -> Icons.Rounded.TableChart
        "sqs", "sns" -> Icons.Rounded.Link
        "ec2", "lightsail", "ecs" -> Icons.Rounded.Dns
        "zones", "domains" -> Icons.Rounded.Language
        else -> group.icon
    }

private val DATEISH = Regex("(?i)(date|time|created|modified|expir|notafter|notbefore|timestamp|At$)")

/** A value as a row says it: a date as "16 Dec 2026" whichever way AWS wrote it, true and false as Yes and No. */
internal fun awsShown(name: String, value: String): String {
    if (value.length >= 10 && value[4] == '-' && value[7] == '-' && value.take(4).all { it.isDigit() }) return repoDate(value) ?: value
    if (DATEISH.containsMatchIn(name.substringAfterLast('.'))) {
        val n = value.toDoubleOrNull()
        val ms = when { n == null -> null; n > 1e12 && n < 5e12 -> n.toLong(); n > 1e9 && n < 5e9 -> (n * 1000).toLong(); else -> null }
        if (ms != null) return repoDate(isoDate(ms)) ?: value
    }
    return when (value) { "true" -> "Yes"; "false" -> "No"; else -> value }
}

/** A kept AWS set's page on AWS. */
internal fun AwsRemote.screen(title: String): Screen = when (list) {
    "s3" -> Screen.AwsBucket(key, "", region, account)
    "smtp" -> Screen.Aws
    else -> Screen.AwsRow(list, key, title, region, account)
}

/** AWS as a tile on the You tab. */
@Composable
fun awsTile(state: AppState): GridTile {
    val v by state.aws.state.collectAsState()
    return GridTile(AwsMark, if (v == KeyState.NotSetUp) Tint.NEUTRAL else AWST, "AWS", v.line()) { state.push(Screen.Aws) }
}

/** The AWS row in a card, on the Account page. */
@Composable
fun AwsLinkRow(state: AppState) {
    val v by state.aws.state.collectAsState()
    LinkRow(AwsMark, if (v == KeyState.NotSetUp) Tint.NEUTRAL else AWST, "AWS", v.line()) { state.push(Screen.Aws) }
}

@Composable
fun AwsScreen(state: AppState) {
    val v by state.aws.state.collectAsState()
    LaunchedEffect(Unit) { state.aws.load() }
    when (val s = v) {
        KeyState.NotSetUp -> NotHere(state, "AWS", AwsMark)
        KeyState.SignedOut -> AwsConnect(state)
        is KeyState.SignedIn -> AwsHome(state, s)
    }
}

/** Not signed in: paste an access key, or use one the vault already holds. */
@Composable
private fun AwsConnect(state: AppState) {
    var sheet by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Page {
        TopBar({ state.pop() })
        DetailHeader("AWS", "Connect AWS", "Keys, secrets and values, S3, SES, servers and domains", AWST) { TintTile(AwsMark, AWST, 84.dp) }
        QuickActions(AWST, listOf(
            QuickAction(Icons.Rounded.Key, "Access key", "An ID and its secret") { sheet = true },
            QuickAction(Icons.Rounded.Add, "New access key", "Opens the AWS console", Icons.AutoMirrored.Rounded.OpenInNew) { runCatching { uri.openUri(AwsAccount.NEW_KEY_URL) } },
        ))
        AwsKeptKeys(state, inSheet = false) {}
        SoftNote("Give the IAM user one policy: ReadOnlyAccess (a job function policy). Never use the root user's key.", Tint.API, Icons.Rounded.Shield)
        // ReadOnlyAccess lists secrets but doesn't open them: this one more policy lets the app read their values.
        Group {
            row {
                LinkRow(Icons.Rounded.Lock, AWST, "Secret values too", "Copy a policy to add to the user as an inline policy", value = "Copy") {
                    state.copy(state.appScope, "Policy", AWS_SECRETS_POLICY)
                }
            }
        }
    }
    if (sheet) KitSheet("AWS access key", AWST, Icons.Rounded.Key, { sheet = false }) { _ ->
        AwsKeyForm(state, "Connect") { name -> state.say(state.appScope, "Connected AWS as $name"); sheet = false }
    }
}

/** The inline policy that lets a ReadOnlyAccess user read Secrets Manager values (and SecureStrings under its own KMS key). */
internal const val AWS_SECRETS_POLICY = """{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "ReadSecretValues",
      "Effect": "Allow",
      "Action": ["secretsmanager:GetSecretValue", "kms:Decrypt"],
      "Resource": "*"
    }
  ]
}"""

/** The fields of an access key. Anything pasted whole (a credentials file, the console's CSV) is read too. */
@Composable
private fun AwsKeyForm(state: AppState, button: String, onDone: (String) -> Unit) {
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var session by remember { mutableStateOf("") }
    var region by remember { mutableStateOf(state.aws.region()) }
    var error by remember { mutableStateOf<String?>(null) }
    val busy = state.isRunning("connect:AWS")
    val raw = listOf(id, secret, session, region).joinToString("\n")
    val ready = remember(raw) { AwsPaste.read(raw) != null }
    fun go() {
        if (busy || !ready) return
        error = null
        state.run("connect:AWS") {
            when (val r = state.aws.signIn(raw)) {
                is SignInResult.Done -> onDone(r.login)
                is SignInResult.Failed -> { error = r.message; state.say(state.appScope, r.message) }
                else -> {}
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VaultTextField(id, { id = it; error = null }, "Access key ID")
        PasswordField(secret, { secret = it; error = null }, "Secret access key", error = error, onDone = { go() })
        if (id.trim().startsWith("ASIA") || session.isNotEmpty()) PasswordField(session, { session = it; error = null }, "Session token")
        VaultTextField(region, { region = it.trim().lowercase() }, "Region")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AwsCatalog.REGIONS.forEach { (code, _) -> Chip(code, AWST, selected = region == code) { region = code } }
        }
        MainButton(if (busy) "Checking…" else button, Modifier.fillMaxWidth(), enabled = !busy && ready) { go() }
    }
}

/** The AWS access keys kept in the vault, each a tap from being signed in with. Those already signed in with are left out. */
@Composable
private fun AwsKeptKeys(state: AppState, inSheet: Boolean, onDone: () -> Unit) {
    val keys by state.vault.apiKeys.collectAsState()
    val held by state.aws.accounts.collectAsState()
    val mine = remember(keys, held) {
        keys.filter { it.family() == "AWS" && it.key.isNotBlank() && (it.keyId.trim().startsWith("AKIA") || it.keyId.trim().startsWith("ASIA")) && !state.aws.holdsId(it.keyId) }
    }
    var failed by remember { mutableStateOf<String?>(null) }
    if (mine.isEmpty()) return
    if (!inSheet) Section("Kept in the vault")
    failed?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
    Group {
        mine.forEach { k ->
            row {
                LinkRow(Icons.Rounded.Key, AWST, k.title, listOfNotNull(maskKey(k.keyId.trim()), k.endpoint.takeIf { it.isNotBlank() }).joinToString(" · ")) {
                    failed = null
                    state.run("connect:AWS") {
                        when (val r = state.aws.signIn(listOf(k.keyId, k.key, k.secret, k.endpoint).joinToString("\n"))) {
                            is SignInResult.Done -> { state.signedOutOf("aws"); state.say(state.appScope, "Reading AWS as ${r.login}"); onDone() }
                            is SignInResult.Failed -> { failed = r.message; state.say(state.appScope, r.message) }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}

/** Signed in: every part of the account the key may read, each list with how much it holds. */
@Composable
private fun AwsHome(state: AppState, s: KeyState.SignedIn) {
    val region = s.orgId.ifBlank { AwsAccount.DEFAULT_REGION }
    val account = s.orgName
    var load by state.fetchedState<Map<String, AwsPart>>("aws-home:$region:$account")
    var error by remember(region, account) { mutableStateOf<String?>(null) }
    // True when AWS no longer takes the key (deleted, made inactive or run out), so another one is offered.
    var bad by remember(region, account) { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    var sheet by remember { mutableStateOf("") }

    LaunchedEffect(round, region, account) {
        // What was read stays until Reload: coming back from a list doesn't ask AWS for everything again.
        if (load != null) return@LaunchedEffect
        state.run("aws-home:$region:$account") {
            val c = state.aws.client ?: return@run
            val k = state.aws.key() ?: return@run
            error = null
            bad = false
            val done = withTimeoutOrNull(75_000) {
                try { load = c.survey(k, region) } catch (e: AwsException) { error = e.message; bad = e.badKey }
                true
            }
            if (done == null) error = "AWS is taking too long to answer. Tap Reload to try again."
        }
    }

    Page {
        TopBar({ state.pop() }) {
            RefreshAction { load = null; round++ }
            ToolbarAction(Icons.Rounded.Public, "Region") { sheet = "region" }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { sheet = "accounts" }
        }
        DetailHeader("AWS", s.name, listOf(account, region).filter { it.isNotBlank() }.joinToString(" · "), AWST) { TintTile(AwsMark, AWST, 84.dp) }
        val l = load
        when {
            error != null -> {
                SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
                if (bad) AwsKeptKeys(state, inSheet = false) { load = null; round++ }
            }
            l == null -> Busy()
            else -> AwsParts(state, l, region, account, state.aws.key()?.temporary == true) { sheet = "smtp" }
        }
    }
    val reload = { load = null; round++ }
    when (sheet) {
        "region" -> AwsRegionSheet(state, region, { sheet = "" }) { state.signedOutOf("aws-home"); reload() }
        "accounts" -> AwsAccountsSheet(state, { sheet = "" }, { sheet = "signout" }) { reload() }
        "signout" -> AwsSignOutSheet(state, region, { sheet = "" }) { sheet = ""; state.signedOutOf("aws"); reload() }
        "smtp" -> AwsSmtpSheet(state, region, account) { sheet = "" }
    }
}

/** The lists of an account by part, the ones that hold something first; the empty and the refused are said in a line each. */
@Composable
private fun AwsParts(state: AppState, l: Map<String, AwsPart>, region: String, account: String, temporary: Boolean, onSmtp: () -> Unit) {
    fun n(vararg ids: String) = ids.sumOf { l[it]?.rows?.size ?: 0 }.toString()
    StatTiles(listOf(
        Stat(Icons.Rounded.Key, Tint.API, n("accesskeys", "keypairs", "servicecreds", "cfkeys"), "Keys"),
        Stat(Icons.Rounded.Lock, Tint.ENV, n("secrets", "params"), "Secrets"),
        Stat(Icons.Rounded.CloudQueue, Tint.CLOUD, n("s3"), "Buckets"),
        Stat(Icons.Rounded.Language, Tint.RECOVERY, n("zones", "domains"), "Domains"),
    ))
    AwsGroup.entries.forEach { g ->
        val lists = AwsCatalog.LISTS.filter { it.group == g && !l[it.id]?.rows.isNullOrEmpty() }
        val mail = g == AwsGroup.MAIL && l["sesaccount"]?.rows != null
        if (lists.isEmpty() && !mail) return@forEach
        LayerHeader(g.icon, g.tint, g.title, null)
        Group {
            lists.forEach { list ->
                val rows = l[list.id]?.rows.orEmpty()
                row {
                    if (list.rows.isEmpty()) {
                        // One row is the whole of it: it opens straight away.
                        val r = rows.first()
                        LinkRow(list.icon, g.tint, list.title, r.facts.joinToString(" · ") { (name, v) -> "${words(name)} ${awsShown(name, v).lowercase()}" }) {
                            state.push(Screen.AwsRow(list.id, r.key, r.title, region, account))
                        }
                    } else LinkRow(list.icon, g.tint, list.title, rows.take(3).joinToString(", ") { it.title } + if (rows.size > 3) "…" else "", value = "${rows.size}") {
                        state.push(Screen.AwsList(list.id, region, account))
                    }
                }
            }
            if (mail && !temporary) row { LinkRow(Icons.Rounded.Key, g.tint, "SMTP sign-in", "email-smtp.$region.amazonaws.com", onClick = onSmtp) }
        }
    }
    val empty = AwsCatalog.LISTS.filter { l[it.id]?.rows?.isEmpty() == true }
    val refused = AwsCatalog.LISTS.filter { l[it.id]?.let { p -> p.rows == null && p.refused } == true }
    val failed = AwsCatalog.LISTS.filter { l[it.id]?.let { p -> p.rows == null && !p.refused } == true }
    if (empty.isNotEmpty()) QuietLine("Nothing in $region: " + empty.joinToString(", ") { it.title })
    // Each with AWS's own words, so the reason can be found (a missing permission, a service not used here).
    if (refused.isNotEmpty()) SoftNote("This key can't read:\n" + refused.joinToString("\n") { "• ${it.title}: ${l[it.id]?.why.orEmpty()}" }, Tint.NEUTRAL, Icons.Rounded.Info)
    if (failed.isNotEmpty()) SoftNote("Not read: ${failed.joinToString(", ") { it.title }}. ${l[failed.first().id]?.why.orEmpty()}", Tint.API, Icons.Rounded.WarningAmber)
}

/** "ProductionAccessEnabled" → "Production access enabled", "DBInstanceArn" → "DB instance ARN". A name written as a variable stays as it is. */
internal fun awsWords(name: String): String {
    val last = name.substringAfterLast('.')
    if ('_' in last || last.none { it.isLowerCase() }) return last
    return last.replace(Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])"), " ").split(' ').mapIndexed { i, w ->
        when {
            w.equals("arn", true) -> "ARN"
            w.length > 1 && w.none { it.isLowerCase() } -> w
            i == 0 -> w
            else -> w.lowercase()
        }
    }.joinToString(" ").replaceFirstChar { it.uppercase() }
}

private fun words(name: String): String = awsWords(name)

@Suppress("UNCHECKED_CAST")
private fun AppState.awsRows(list: String, region: String, account: String): List<AwsRow>? =
    (fetched["aws-list:$list:$region:$account"] as? List<AwsRow>) ?: (fetched["aws-home:$region:$account"] as? Map<String, AwsPart>)?.get(list)?.rows

/** One list of the account: its rows, each opening to all AWS says of it. */
@Composable
fun AwsListScreen(state: AppState, listId: String, region: String, account: String) {
    val list = AwsCatalog.of(listId) ?: run { NotHere(state, "AWS", AwsMark); return }
    var own by state.fetchedState<List<AwsRow>>("aws-list:$listId:$region:$account")
    var error by remember(listId, region) { mutableStateOf<String?>(null) }
    var round by remember(listId, region) { mutableStateOf(0) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable(listId, region) { mutableStateOf("") }
    val rows = own ?: state.awsRows(listId, region, account)
    LaunchedEffect(listId, region, round) {
        if (rows != null && round == 0) return@LaunchedEffect
        val c = state.aws.client ?: return@LaunchedEffect
        val k = state.aws.key(account) ?: run { error = "Connect AWS first."; return@LaunchedEffect }
        error = null
        try { own = withTimeoutOrNull(45_000) { c.rows(k, region, list) } ?: run { error = "AWS is taking too long to answer. Tap Reload to try again."; null } } catch (e: AwsException) { error = e.message }
    }
    Page {
        TopBar({ state.pop() }) { RefreshAction { own = null; round++ } }
        DetailHeader("AWS · ${if (list.global) "every Region" else region}", list.title, null, list.group.tint) { TintTile(list.icon, list.group.tint, 84.dp) }
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            rows == null -> Busy()
            rows.isEmpty() -> SoftNote("Nothing here in $region.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                if (rows.size > 12) VaultTextField(filter, { filter = it }, "Search", FormPadding.padding(top = 8.dp, bottom = 8.dp).sinkAway())
                val shown = rows.filter { r -> filter.isBlank() || r.title.contains(filter.trim(), ignoreCase = true) || r.facts.any { it.second.contains(filter.trim(), ignoreCase = true) } }
                Group {
                    shown.take(300).forEach { r ->
                        row {
                            LinkRow(list.icon, list.group.tint, r.title, r.facts.joinToString(" · ") { awsShown(it.first, it.second) }.takeIf { it.isNotBlank() }) {
                                state.push(if (list.id == "s3") Screen.AwsBucket(r.title, "", r.node.str("BucketRegion") ?: region, account) else Screen.AwsRow(list.id, r.key, r.title, region, account))
                            }
                        }
                    }
                }
                if (shown.isEmpty()) SoftNote("Nothing matches.", Tint.NEUTRAL)
                if (shown.size > 300) QuietLine("The first 300 of ${shown.size}. Search to find the rest.")
            }
        }
    }
}

/** What an app needs of one row, as entries of a set: its values first, then the names it is reached by. */
private fun awsEntries(list: AwsList, row: AwsNode, values: List<AwsValue>, region: String): List<EnvEntry> =
    (values.map { EnvEntry(it.name, it.value, secret = it.secret) } +
        list.keep.mapNotNull { (name, path) -> row.str(path)?.let { EnvEntry(name, it, secret = false) } } +
        listOfNotNull(EnvEntry("AWS_REGION", region, secret = false).takeIf { !list.global && list.keep.isNotEmpty() })).distinctBy { it.key }

/**
 * The top-bar tiles that keep something of AWS in a project. Once kept, a tile opens what was kept, and
 * another brings it up to date when AWS has since changed.
 */
@Composable
internal fun AwsKeep(state: AppState, remote: AwsRemote, name: String, word: String, entries: List<EnvEntry>) {
    val sets by state.vault.envFiles.collectAsState()
    val saved = remember(sets, remote.id) { sets.firstOrNull { it.serviceKind == Service.AWS && it.remoteId == remote.id } }
    var asking by remember(remote.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (entries.isEmpty()) return
    fun keep(projectId: String, repo: String, app: String) {
        val made = state.vault.saveEnv(EnvFile(
            project = name, environment = word, kind = Service.AWS.storedKind, service = Service.AWS.label,
            entries = entries, remoteId = remote.id, projectId = projectId, repo = repo, app = app,
        ))
        val where = state.vault.projects.value.firstOrNull { it.id == projectId }?.name
        state.say(scope, if (where != null) "Kept ${made.project} in $where" else "Kept ${made.project}")
    }
    if (saved == null) ToolbarAction(Icons.Rounded.CreateNewFolder, "Keep in a project") { if (state.vault.projects.value.isEmpty()) keep("", "", "") else asking = true }
    else {
        val changed = entries.any { e -> saved.entries.none { it.key == e.key && it.value == e.value && !it.gone } }
        if (changed) ToolbarAction(Icons.Rounded.Save, "Update the kept copy") {
            state.vault.saveEnv(DbSets.refreshed(saved, entries).copy(remoteId = remote.id))
            state.say(scope, "Updated ${saved.project}")
        }
        ToolbarAction(Icons.Rounded.FolderSpecial, "Kept in a project") { state.push(Screen.EnvView(saved.id)) }
    }
    if (asking) SaveInSheet(state, null, null, { asking = false }) { projectId, repo, app, _ -> keep(projectId, repo, app) }
}

/** Where a list's page is in the AWS console. */
private fun consoleUrl(list: AwsList, region: String): String? {
    if (list.console.isEmpty()) return null
    val base = list.console.substringBefore('#')
    val rest = list.console.substringAfter('#', "")
    return "https://$region.console.aws.amazon.com/$base?region=$region" + if (rest.isEmpty()) "" else "#$rest"
}

/** One thing on AWS: the values an app reads from it, against the vault, and everything else AWS says of it. */
@Composable
fun AwsRowScreen(state: AppState, listId: String, key: String, title: String, region: String, account: String) {
    val list = AwsCatalog.of(listId) ?: run { NotHere(state, "AWS", AwsMark); return }
    var row by remember(listId, key, region) { mutableStateOf(state.awsRows(listId, region, account)?.firstOrNull { it.key == key }) }
    var opened by remember(listId, key, region) { mutableStateOf<AwsNode?>(null) }
    var busy by remember(listId, key, region) { mutableStateOf(true) }
    var error by remember(listId, key, region) { mutableStateOf<String?>(null) }
    var round by remember(listId, key, region) { mutableStateOf(0) }
    var all by remember(listId, key, region) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val held = rememberHeld(state)
    LaunchedEffect(listId, key, region, round) {
        val c = state.aws.client ?: return@LaunchedEffect
        val k = state.aws.key(account) ?: run { error = "Connect AWS first."; busy = false; return@LaunchedEffect }
        error = null
        busy = true
        val done = withTimeoutOrNull(45_000) {
            try {
                if (row == null || round > 0) row = c.rows(k, region, list).firstOrNull { it.key == key }
                if (row == null) error = "This is no longer on AWS in $region."
                else if (list.open != null) opened = c.open(k, region, list, key)
            } catch (e: AwsException) { error = e.message }
            true
        }
        if (done == null) error = "AWS is taking too long to answer. Tap Reload to try again."
        busy = false
    }
    val r = row
    val values = remember(r, opened) { if (r == null) emptyList() else list.values?.invoke(r.node, opened, title).orEmpty() }
    val tint = list.group.tint
    Page {
        TopBar({ state.pop() }) {
            if (r != null) AwsKeep(state, AwsRemote(listId, region, account, key), title, list.one, awsEntries(list, r.node, values, region))
            consoleUrl(list, region)?.let { url -> ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open the AWS console") { runCatching { uri.openUri(url) } } }
            RefreshAction { opened = null; round++ }
        }
        DetailHeader(list.one, title, if (list.global) "Every Region" else region, tint) { TintTile(list.icon, tint, 84.dp) }
        error?.let { SoftNote(it, if (r == null) Tint.DANGER else Tint.API, Icons.Rounded.WarningAmber) }
        if (r == null) { if (busy) Busy(); return@Page }
        if (values.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Tune, Tint.ENV, "Values", "${values.size}")
            Group { values.forEach { v -> row { CfVarRow(state, CfVar(v.name, v.value, false), held, "AWS", tint, "AWS", hide = v.secret) } } }
        }
        // Everything AWS said: the list's own facts, then what opening it added. A value named as hidden shows as dots.
        val secret = values.filter { it.secret }.map { it.value }.toSet()
        // What is already above as a value isn't said twice.
        val above = values.map { it.name to it.value }.toSet()
        val facts = remember(r, opened, above) { (r.node.leaves() + opened?.leaves().orEmpty()).distinct().filter { (n, v) -> (n.substringAfterLast('.') to v) !in above } }
        if (busy && list.open != null && opened == null) Busy()
        if (facts.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Info, Tint.NEUTRAL, "Details", "${facts.size}")
            Group {
                (if (all) facts else facts.take(40)).forEach { (name, value) ->
                    val hidden = name.substringAfterLast('.').substringBefore(' ') in list.hidden || value in secret
                    row { CopyRow(state, if (hidden) Icons.Rounded.Lock else Icons.Rounded.Info, words(name), if (hidden) "••••••••" else DbBrowse.short(awsShown(name, value), 120), words(name), value, if (hidden) Tint.API else Tint.NEUTRAL) }
                }
                if (!all && facts.size > 40) row { LinkRow(Icons.Rounded.Add, Tint.NEUTRAL, "Show all ${facts.size}") { all = true } }
            }
        }
    }
}

/** One folder of an S3 bucket: the folders in it to open, the files to copy the path of or make a link to. */
@Composable
fun AwsBucketScreen(state: AppState, bucket: String, prefix: String, region: String, account: String) {
    var found by remember(bucket, prefix) { mutableStateOf<AwsFiles?>(null) }
    var note by remember(bucket, prefix) { mutableStateOf<String?>(null) }
    var round by remember(bucket, prefix) { mutableStateOf(0) }
    var open by remember(bucket, prefix) { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    LaunchedEffect(bucket, prefix, round) {
        val c = state.aws.client ?: return@LaunchedEffect
        val k = state.aws.key(account) ?: run { note = "Connect AWS first."; return@LaunchedEffect }
        note = null
        try { found = withTimeoutOrNull(45_000) { c.files(k, region, bucket, prefix) } ?: run { note = "AWS is taking too long to answer. Tap Reload to try again."; null } } catch (e: AwsException) { note = e.message }
    }
    val o = found
    val at = o?.region ?: region
    Page {
        TopBar({ state.pop() }) {
            if (prefix.isEmpty()) AwsKeep(state, AwsRemote("s3", at, account, bucket), bucket, "S3 bucket", listOf(
                EnvEntry("S3_BUCKET", bucket, secret = false), EnvEntry("AWS_REGION", at, secret = false), EnvEntry("S3_ENDPOINT", "https://s3.$at.amazonaws.com", secret = false),
            ))
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open the AWS console") { runCatching { uri.openUri("https://$at.console.aws.amazon.com/s3/buckets/$bucket?region=$at") } }
            RefreshAction { found = null; round++ }
        }
        val folder = prefix.trimEnd('/').substringAfterLast('/')
        DetailHeader(if (prefix.isEmpty()) "S3 bucket" else bucket, if (prefix.isEmpty()) bucket else folder, if (prefix.isEmpty()) at else prefix.trimEnd('/'), Tint.CLOUD) {
            TintTile(if (prefix.isEmpty()) Icons.Rounded.CloudQueue else Icons.Rounded.Folder, Tint.CLOUD, 84.dp)
        }
        note?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        if (o == null) { if (note == null) Busy(); return@Page }
        StatTiles(listOf(
            Stat(Icons.AutoMirrored.Rounded.InsertDriveFile, Tint.CLOUD, DbBrowse.compact(o.files.size.toLong()) + if (o.more) "+" else "", if (o.files.size == 1) "File" else "Files"),
            Stat(Icons.Rounded.Folder, Tint.LOGIN, "${o.folders.size}", if (o.folders.size == 1) "Folder" else "Folders"),
            Stat(Icons.Rounded.DataUsage, Tint.API, DbBrowse.size(o.files.sumOf { it.bytes }), "Size"),
        ))
        if (o.files.isEmpty() && o.folders.isEmpty()) { SoftNote(if (prefix.isEmpty()) "This bucket is empty." else "This folder is empty.", Tint.NEUTRAL, Icons.Rounded.Info); return@Page }
        if (o.folders.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Folder, Tint.LOGIN, "Folders", "${o.folders.size}")
            Group { o.folders.forEach { f -> row { LinkRow(Icons.Rounded.Folder, Tint.LOGIN, f.removePrefix(prefix).trimEnd('/')) { state.push(Screen.AwsBucket(bucket, f, at, account)) } } } }
        }
        if (o.files.isNotEmpty()) {
            LayerHeader(Icons.AutoMirrored.Rounded.InsertDriveFile, Tint.CLOUD, "Files", if (o.more) "first ${o.files.size} · not saved" else "live · not saved")
            Group {
                o.files.forEach { f ->
                    row {
                        LinkRow(fileIcon("", f.key), Tint.CLOUD, f.key.removePrefix(prefix),
                            listOfNotNull(DbBrowse.size(f.bytes), f.modified.takeIf { it.isNotBlank() }?.let { repoDate(it) }).joinToString(" · ")) { open = f.key }
                    }
                }
            }
        }
    }
    open?.let { file -> AwsFileSheet(state, bucket, file, at, account) { open = null } }
}

/** One file of a bucket: its path to copy, and a link to it that stops working on its own. */
@Composable
private fun AwsFileSheet(state: AppState, bucket: String, file: String, region: String, account: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val key = remember(account) { state.aws.key(account) }
    KitSheet(file.substringAfterLast('/'), Tint.CLOUD, Icons.AutoMirrored.Rounded.InsertDriveFile, onDismiss, subtitle = "$bucket · $region") { close ->
        Group {
            row { CopyRow(state, Icons.Rounded.ContentCopy, "Path", file, "File path", file, Tint.CLOUD) }
            row { CopyRow(state, Icons.Rounded.Link, "S3 address", "s3://$bucket/$file", "S3 address", "s3://$bucket/$file", Tint.CLOUD) }
        }
        val c = state.aws.client
        if (key != null && c != null) {
            LayerHeader(Icons.Rounded.Schedule, Tint.API, "A link that ends", null)
            QuickActions(Tint.API, listOf("1 hour" to 3600, "1 day" to 86400, "7 days" to 604800).map { (label, seconds) ->
                QuickAction(Icons.Rounded.Link, label) { state.copy(scope, "A link that ends in $label", c.link(key, region, bucket, file, seconds)); close {} }
            })
            SoftNote("Anyone with the link can open the file until it ends." + if (key.temporary) " It also stops when this temporary key does." else "", Tint.API, Icons.Rounded.WarningAmber)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** What an SMTP client needs to send through SES in this Region. The password is worked out here from the secret access key, by AWS's own steps. */
@Composable
private fun AwsSmtpSheet(state: AppState, region: String, account: String, onDismiss: () -> Unit) {
    val key = remember(account) { state.aws.key(account) }
    val host = "email-smtp.$region.amazonaws.com"
    val password = remember(key, region) { key?.takeIf { !it.temporary }?.let { AwsSign.smtpPassword(it.secret, region) } }
    KitSheet("SES SMTP sign-in", Tint.CODE, Icons.Rounded.Mail, onDismiss, subtitle = region, actions = {
        if (key != null && password != null) AwsKeep(state, AwsRemote("smtp", region, account, key.id), "SES SMTP", "SES SMTP", listOf(
            EnvEntry("SMTP_HOST", host, secret = false), EnvEntry("SMTP_PORT", "587", secret = false),
            EnvEntry("SMTP_USERNAME", key.id, secret = false), EnvEntry("SMTP_PASSWORD", password, secret = true),
        ))
    }) { _ ->
        if (key == null || password == null) SoftNote("A temporary key has no SMTP password. Sign in with an IAM user's access key to get one.", Tint.API, Icons.Rounded.Info)
        else {
            Group {
                row { CopyRow(state, Icons.Rounded.Dns, "Server", host, "SMTP server", host, Tint.CODE) }
                row { CopyRow(state, Icons.Rounded.Tune, "Port", "587 with STARTTLS, or 465 with TLS", "SMTP port", "587", Tint.CODE) }
                row { CopyRow(state, Icons.Rounded.Person, "User name", maskKey(key.id), "SMTP user name", key.id, Tint.CODE) }
                row { CopyRow(state, Icons.Rounded.Lock, "Password", "••••••••", "SMTP password", password, Tint.CODE) }
            }
            SoftNote("It sends only if this key's IAM user is allowed ses:SendRawEmail, and only in $region.", Tint.API, Icons.Rounded.Info)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Which Region the pages read. A list that is the same in every Region (IAM, Route 53, CloudFront) doesn't change. */
@Composable
private fun AwsRegionSheet(state: AppState, now: String, onDismiss: () -> Unit, onChanged: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    KitSheet("Region", AWST, Icons.Rounded.Public, onDismiss, subtitle = now) { close ->
        fun use(code: String) { if (code != now) { state.aws.useRegion(code); close { onChanged() } } else close {} }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultTextField(typed, { typed = it.trim().lowercase() }, "Another Region", onDone = { if (AwsPaste.REGION.matches(typed)) use(typed) })
            if (AwsPaste.REGION.matches(typed)) MainButton("Read $typed", Modifier.fillMaxWidth()) { use(typed) }
            AwsCatalog.REGIONS.forEach { (code, place) -> ChoiceRow(place, code, code == now, AWST, Icons.Rounded.Public) { use(code) } }
        }
    }
}

/** Every AWS account signed in, to read with another, add one or sign out of the one in use. */
@Composable
private fun AwsAccountsSheet(state: AppState, onDismiss: () -> Unit, onSignOut: () -> Unit, onChanged: () -> Unit) {
    val accounts by state.aws.accounts.collectAsState()
    var adding by remember { mutableStateOf(false) }
    KitSheet("AWS accounts", AWST, AwsMark, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { a ->
                ChoiceRow(a.name, listOfNotNull(a.orgName.takeIf { it.isNotBlank() }, "••••" + a.tail).joinToString(" · "), a.current, AWST, Icons.Rounded.AccountCircle) {
                    if (!a.current) { state.aws.use(a.at); state.signedOutOf("aws"); close { onChanged() } }
                }
            }
            if (adding) {
                AwsKeptKeys(state, inSheet = true) { close { onChanged() } }
                AwsKeyForm(state, "Add") { name -> state.signedOutOf("aws"); state.say(state.appScope, "Reading AWS as $name"); close { onChanged() } }
            }
        }
        if (!adding) Group {
            row { LinkRow(Icons.Rounded.Add, AWST, "Add an account") { adding = true } }
            row { LinkRow(Icons.AutoMirrored.Rounded.Logout, Tint.NEUTRAL, "Sign out of ${accounts.firstOrNull { it.current }?.name ?: "AWS"}") { close { onSignOut() } } }
        }
    }
}

/**
 * Signing out of one AWS account. Its key leaves the sign-in and stays in the vault as an access key,
 * unless that is switched off: signing in again is then a tap.
 */
@Composable
private fun AwsSignOutSheet(state: AppState, region: String, onCancel: () -> Unit, onDone: () -> Unit) {
    val v by state.aws.state.collectAsState()
    val who = (v as? KeyState.SignedIn)?.name.orEmpty()
    val keys by state.vault.apiKeys.collectAsState()
    val key: AwsKey? = remember(v) { state.aws.key() }
    val there = remember(keys, key) { keys.firstOrNull { key != null && it.keyId.trim() == key.id } }
    var keep by remember { mutableStateOf(true) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    KitSheet("Sign out of AWS?", Tint.PROJECT, Icons.AutoMirrored.Rounded.Logout, onCancel, subtitle = who.takeIf { it.isNotBlank() }) { close ->
        if (there != null) Text("The access key stays in the vault as ${there.title}.", style = MaterialTheme.typography.bodyLarge, color = quiet)
        else {
            ChoiceRow("Keep the access key in the vault", null, keep, Tint.API, Icons.Rounded.Key) { keep = !keep }
            if (!keep) {
                Spacer(Modifier.size(10.dp))
                Text("The access key is removed from this device. It still works until you delete it on AWS.", style = MaterialTheme.typography.bodyMedium, color = quiet)
            }
        }
        Spacer(Modifier.size(20.dp))
        MainButton("Sign out", Modifier.fillMaxWidth()) {
            close {
                if (there == null && keep && key != null) state.vault.saveApiKey(ApiKeyItem(
                    name = listOf("AWS", who).filter { it.isNotBlank() }.joinToString(" · "), service = "AWS", key = key.secret, keyId = key.id, secret = key.session,
                    endpoint = region, sort = if (key.temporary) "temporary" else "access", envName = "AWS_SECRET_ACCESS_KEY", url = AwsAccount.NEW_KEY_URL,
                ))
                state.aws.signOut()
                onDone()
            }
        }
        Spacer(Modifier.size(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth()) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}
