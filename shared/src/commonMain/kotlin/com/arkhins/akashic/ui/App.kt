package com.arkhins.akashic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.VaultMark
import com.arkhins.akashic.ui.screens.AppearanceScreen
import com.arkhins.akashic.ui.screens.KeystoreAddScreen
import com.arkhins.akashic.ui.screens.KeystoreCreateScreen
import com.arkhins.akashic.ui.screens.ApiKeyEditScreen
import com.arkhins.akashic.ui.screens.ApiKeyViewScreen
import com.arkhins.akashic.ui.screens.ProjectEditScreen
import com.arkhins.akashic.ui.screens.ProjectViewScreen
import com.arkhins.akashic.ui.screens.BackupScreen
import com.arkhins.akashic.ui.screens.KeystoreViewScreen
import com.arkhins.akashic.ui.screens.ChangePasswordScreen
import com.arkhins.akashic.ui.screens.CodesTab
import com.arkhins.akashic.ui.screens.EnvEditScreen
import com.arkhins.akashic.ui.screens.EnvViewScreen
import com.arkhins.akashic.ui.screens.ImportLoginsScreen
import com.arkhins.akashic.ui.screens.LoginDetailScreen
import com.arkhins.akashic.ui.screens.LoginEditScreen
import com.arkhins.akashic.ui.screens.EditCodeScreen
import com.arkhins.akashic.ui.screens.ImportScreen
import com.arkhins.akashic.ui.screens.ManualEntryScreen
import com.arkhins.akashic.ui.screens.RecoveryKitScreen
import com.arkhins.akashic.ui.screens.SecurityScreen
import com.arkhins.akashic.ui.screens.SetupFlow
import com.arkhins.akashic.ui.screens.UnlockScreen
import com.arkhins.akashic.ui.screens.YouTab
import com.arkhins.akashic.ui.theme.AkashicTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The whole app. [shell] draws the unlocked app in place of the phone's tabs and pages (the Windows
 * app's own window layout), with [shellKeys] as its keyboard shortcuts and [font] as its font.
 */
@Composable
fun AkashicApp(
    state: AppState,
    shell: (@Composable () -> Unit)? = null,
    shellKeys: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null,
    font: androidx.compose.ui.text.font.FontFamily? = null,
) {
    val settings by state.settings.state.collectAsState()
    val unlocked by state.vault.unlocked.collectAsState()
    val skyTone = rememberSkyTone(state.skyPreview ?: settings.skyMinute.takeIf { it >= 0 })
    // The sky on the unlock screen, also on the four tabs, or on every page, as the user picked.
    val skyOn = settings.sky && when (settings.skyScope) {
        0 -> !unlocked || state.setupInProgress
        1 -> !unlocked || state.setupInProgress || state.top == Screen.Tabs
        else -> true
    }

    AkashicTheme(settings, state.platform.dynamicColors, font, sky = if (skyOn) skyTone.tone else null) {
        Box(
            Modifier
                .fillMaxSize()
                .background(if (skyOn) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background)
                // Any touch or key counts as activity for the auto-lock.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) { awaitPointerEvent(PointerEventPass.Initial); state.touch() }
                    }
                }
                .onPreviewKeyEvent { e ->
                    state.touch()
                    if (unlocked && !state.setupInProgress && shellKeys != null) shellKeys(e)
                    else if (e.type == KeyEventType.KeyUp && e.key == Key.Escape) state.pop()
                    else if (unlocked && !state.setupInProgress) state.shortcut(e)
                    else false
                },
        ) {
            if (skyOn) SkyBackground(skyTone)
            // Text outside a card defaults to the page's text colour, never Material's black.
            CompositionLocalProvider(
                LocalSkyOn provides skyOn,
                LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                com.arkhins.akashic.ui.screens.LocalValueView provides settings.valueView,
                // Only an open vault can be pulled down to sync; the unlock and setup pages have none.
                com.arkhins.akashic.ui.components.LocalAppState provides state.takeIf { unlocked && !state.setupInProgress },
            ) {
                when {
                    state.setupInProgress -> SetupFlow(state)
                    !unlocked -> UnlockScreen(state)
                    else -> {
                        if (shell != null) shell() else Unlocked(state)
                        // A picture tapped on any page opens over everything.
                        com.arkhins.akashic.ui.components.IconPreviewHost(state)
                        com.arkhins.akashic.ui.screens.UpdateSheet()
                        val scope = androidx.compose.runtime.rememberCoroutineScope()
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            val v = state.vault
                            val has = v.savedCount() > 0
                            state.offerWhatsNew(scope, com.arkhins.akashic.update.AppInfo.label(), has)
                        }
                        if (state.whatsNew) com.arkhins.akashic.ui.screens.WhatsNewSheet { state.whatsNew = false }
                        if (state.tutorial) com.arkhins.akashic.ui.screens.TutorialSheet { state.tutorial = false }
                    }
                }
            }
            SnackbarHost(
                state.snackbar,
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 88.dp),
            ) { data ->
                Snackbar(data, containerColor = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface)
            }
            if (unlocked && !state.setupInProgress) com.arkhins.akashic.ui.screens.AlertBanner(state, Modifier.align(Alignment.TopCenter))
        }
    }

    // A delete that says nothing itself still offers its Undo.
    LaunchedEffect(Unit) { state.watchBin() }
    // Once a day the vault is kept as a restore point; what has waited 30 days in the bin goes.
    LaunchedEffect(unlocked) {
        if (!unlocked) return@LaunchedEffect
        state.vault.sweepBin()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { state.vault.dailyPoint() }
    }
    LaunchedEffect(unlocked) { if (unlocked) { state.applyPendingPick(); state.applyPendingOpen(); state.account.load(); state.github.load(); state.vercel.load(); state.neon.load(); state.supabase.load(); state.cloudflare.load(); state.netlify.load(); state.aws.load(); state.firebase.load(); state.googleContacts.load() } }
    // Google Contacts: a sync as the vault opens, and a few seconds after a contact changes here.
    LaunchedEffect(unlocked) {
        if (!unlocked) return@LaunchedEffect
        if (state.googleContacts.linked) state.appScope.launch { state.googleContacts.sync() }
        state.appScope.launch { runCatching { com.arkhins.akashic.ui.screens.shrinkFamilyPhotos(state.vault) } }
        state.vault.contacts.collectLatest { list ->
            if (state.googleContacts.linked && list.any { it.unsent }) {
                kotlinx.coroutines.delay(4000)
                state.appScope.launch { state.googleContacts.sync() }
            }
        }
    }
    LaunchedEffect(unlocked) {
        while (unlocked) { delay(1000); state.checkIdle() }
    }
    // Birthday reminders while the app is open, locked or not (Windows has no other way to give them).
    LaunchedEffect(Unit) { while (true) { runCatching { birthdayCheck(state) }; delay(60_000L) } }
    // Alerts, only while the vault is open: the services every few minutes (each set at most every
    // 15), a backup gone old once a day, sync stopping, and a new version.
    LaunchedEffect(unlocked) {
        if (!unlocked) return@LaunchedEffect
        launch { while (true) { delay(5 * 60_000L); state.watch.checkAll(); state.saveWatchList() } }
        // What the hourly check may use while the vault is locked follows the sign-ins and its switch.
        launch {
            kotlinx.coroutines.flow.combine(state.github.state, state.vercel.state, state.settings.state) { g, v, s -> Triple(g, v, s.backgroundChecks) }
                .distinctUntilChanged().collectLatest { delay(2000); state.saveWatchList() }
        }
        // The birthdays kept for reminders while locked follow the contacts.
        launch {
            kotlinx.coroutines.flow.combine(state.vault.contacts, state.settings.state) { c, s -> Triple(c, s.birthdayReminders, s.birthdayAnniversaries) }
                .distinctUntilChanged().collectLatest { delay(2000); state.saveWatchList() }
        }
        delay(20_000)
        val s = state.settings.state.value
        val v = state.vault
        val items = v.savedCount()
        val now = com.arkhins.akashic.platform.nowMillis()
        if (items > 0 && !state.setupInProgress && backupDue(s.lastBackupAt, s.backupNagAt, now)) {
            state.settings.update { it.copy(backupNagAt = now) }
            state.alert(
                AlertKind.BACKUP_OLD, if (s.lastBackupAt == 0L) "No backup yet" else "Backup is over a month old",
                "Save a backup file somewhere safe", "backup",
            )
        }
    }
    val syncState by state.sync.state.collectAsState()
    LaunchedEffect(syncState) {
        (syncState as? com.arkhins.akashic.sync.SyncState.Failed)?.let { state.alert(AlertKind.SYNC_FAILED, "Sync stopped", it.message, "account") }
    }
    LaunchedEffect(unlocked) {
        if (!unlocked) return@LaunchedEffect
        com.arkhins.akashic.update.AppUpdates.updater?.stage?.collect { st ->
            if (st is com.arkhins.akashic.update.UpdateStage.Available) state.alert(AlertKind.UPDATE, "Akashic ${st.info.version} is ready", "Tap to update", "update")
        }
    }
    // Cloud sync while the vault is open and the account is verified: now, a few seconds after each
    // change, and every five minutes for changes made on other devices.
    val account by state.account.state.collectAsState()
    // Not during setup: bringing a vault from the account signs in to an empty vault first, which
    // must not be sent up over nothing.
    val syncing = unlocked && !state.setupInProgress && account is com.arkhins.akashic.sync.AccountState.SignedIn
    LaunchedEffect(syncing) {
        if (!syncing) { state.sync.reset(); return@LaunchedEffect }
        launch { while (true) { state.sync.syncNow(); delay(5 * 60_000L) } }
        var seen = state.vault.changes.value
        while (true) {
            delay(4_000)
            val now = state.vault.changes.value
            if (now != seen) { seen = now; state.sync.syncNow(); seen = state.vault.changes.value }
        }
    }
}

@Composable
private fun Unlocked(state: AppState) {
    PlatformBackHandler(enabled = state.stack.size > 1) { state.pop() }
    val settings by state.settings.state.collectAsState()
    val bar = remember { com.arkhins.akashic.ui.components.BarState() }
    // A new page or tab starts with the bar showing.
    LaunchedEffect(state.topKey, state.tab) { bar.away = false }
    val hides by androidx.compose.runtime.rememberUpdatedState(settings.hideBar)
    val watch = remember(bar) { bar.watcher { hides } }
    val real = androidx.compose.ui.platform.LocalHapticFeedback.current
    val haptics = remember(real, settings.tapHaptics, settings.holdHaptics) { com.arkhins.akashic.ui.components.ChosenHaptics(real, settings.tapHaptics, settings.holdHaptics) }
    // A computer-sized window keeps a sidebar on every page; a phone has the floating tab bar.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val side = maxWidth >= SIDEBAR_FROM
    // A tablet's four tabs have the rail at the side instead.
    val rail = !side && maxWidth >= 720.dp && state.top == Screen.Tabs
    val motion = remember(settings.growRows, settings.scrollHaptics, settings.hapticStrength, real, side) {
        com.arkhins.akashic.ui.components.Motion(settings.growRows, settings.scrollHaptics, settings.hapticStrength, real, bar.takeIf { !side })
    }
    Row(Modifier.fillMaxSize()) {
    if (side) SideBar(state)
    CompositionLocalProvider(
        LocalSideBar provides side,
        com.arkhins.akashic.ui.components.LocalBar provides bar.takeIf { !side },
        com.arkhins.akashic.ui.components.LocalMotion provides motion,
        androidx.compose.ui.platform.LocalHapticFeedback provides haptics,
    ) {
    Box(Modifier.weight(1f).fillMaxHeight().nestedScroll(watch)) {
        PageArea(state, Modifier.fillMaxSize())
        if (!side && !rail) FloatingBar(state, bar, Modifier.align(Alignment.BottomCenter))
    }
    }
    }
    }
}

/**
 * The page on top, each open page keeping its scroll and other state so coming back finds it where
 * it was left. [tabs] draws the first page: the phone's four tabs, or the Windows app's own panes.
 */
@Composable
internal fun PageArea(state: AppState, modifier: Modifier = Modifier, tabs: @Composable () -> Unit = { TabsScaffold(state) }) {
    val scope = rememberCoroutineScope()
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val kept = remember { mutableSetOf<String>() }
    LaunchedEffect(state.topKey, state.tab) {
        val open = state.openKeys()
        (kept - open).forEach { pages.removeState(it) }
        kept.clear(); kept += open
    }
        AnimatedContent(
            targetState = state.topKey to state.top,
            contentKey = { it.first },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = modifier,
        ) { (key, screen) ->
          pages.SaveableStateProvider(key) {
          Box(Modifier.fillMaxSize()) {
        when (screen) {
            Screen.Tabs -> tabs()
            Screen.Scanner -> {
                val scanner = state.platform.qrScanner
                if (scanner != null) scanner({ text -> state.pop(); state.addFromQr(text, scope) }, { state.pop() })
            }
            is Screen.ScanKey -> {
                val scanner = state.platform.qrScanner
                if (scanner != null) scanner({ text -> state.pop(); state.keyFromQr(screen.id, text, scope) }, { state.pop() })
            }
            Screen.AddManual -> ManualEntryScreen(state)
            Screen.Import -> ImportScreen(state)
            is Screen.CodeView -> com.arkhins.akashic.ui.screens.CodeViewScreen(state, screen.id)
            is Screen.EditCode -> EditCodeScreen(state, screen.id)
            Screen.Appearance -> AppearanceScreen(state)
            Screen.Security -> SecurityScreen(state)
            Screen.Account -> com.arkhins.akashic.ui.screens.AccountScreen(state)
            Screen.ChangePassword -> ChangePasswordScreen(state)
            Screen.RecoveryKit -> RecoveryKitScreen(state)
            Screen.Bin -> com.arkhins.akashic.ui.screens.BinScreen(state)
            Screen.Points -> com.arkhins.akashic.ui.screens.PointsScreen(state)
            is Screen.LoginDetail -> LoginDetailScreen(state, screen.id)
            is Screen.LoginEdit -> LoginEditScreen(state, screen.id, screen.url, screen.name)
            is Screen.Site -> com.arkhins.akashic.ui.screens.SiteScreen(state, screen.key)
            Screen.ImportLogins -> ImportLoginsScreen(state)
            is Screen.EnvView -> EnvViewScreen(state, screen.id)
            is Screen.PlaceView -> com.arkhins.akashic.ui.screens.PlaceViewScreen(state, screen.ids)
            is Screen.EnvEdit -> EnvEditScreen(state, screen.id, screen.kind, screen.projectId, screen.repo, screen.name, screen.service, screen.environment, screen.format, screen.fileName)
            is Screen.KeystoreAdd -> KeystoreAddScreen(state, screen.projectId, screen.repo, screen.use)
            is Screen.KeystoreCreate -> KeystoreCreateScreen(state, screen.projectId, screen.repo, screen.addTo)
            is Screen.KeystoreMerge -> com.arkhins.akashic.ui.screens.KeystoreMergeScreen(state, screen.id)
            is Screen.ApiKeyView -> ApiKeyViewScreen(state, screen.id)
            is Screen.CardView -> com.arkhins.akashic.ui.screens.CardViewScreen(state, screen.id)
            is Screen.CardEdit -> com.arkhins.akashic.ui.screens.CardEditScreen(state, screen.id)
            is Screen.BankView -> com.arkhins.akashic.ui.screens.BankViewScreen(state, screen.id)
            is Screen.BankEdit -> com.arkhins.akashic.ui.screens.BankEditScreen(state, screen.id)
            is Screen.UpiView -> com.arkhins.akashic.ui.screens.UpiViewScreen(state, screen.id)
            is Screen.UpiEdit -> com.arkhins.akashic.ui.screens.UpiEditScreen(state, screen.id)
            is Screen.PasscodeView -> com.arkhins.akashic.ui.screens.PasscodeViewScreen(state, screen.id)
            is Screen.PasscodeEdit -> com.arkhins.akashic.ui.screens.PasscodeEditScreen(state, screen.id)
            is Screen.IdView -> com.arkhins.akashic.ui.screens.IdViewScreen(state, screen.id)
            is Screen.IdEdit -> com.arkhins.akashic.ui.screens.IdEditScreen(state, screen.id, screen.kind)
            is Screen.VehicleView -> com.arkhins.akashic.ui.screens.VehicleViewScreen(state, screen.id)
            is Screen.VehicleEdit -> com.arkhins.akashic.ui.screens.VehicleEditScreen(state, screen.id)
            is Screen.ContactView -> com.arkhins.akashic.ui.screens.ContactViewScreen(state, screen.id)
            is Screen.ContactEdit -> com.arkhins.akashic.ui.screens.ContactEditScreen(state, screen.id)
            Screen.ContactLabels -> com.arkhins.akashic.ui.screens.ContactLabelsScreen(state)
            Screen.ContactSettings -> com.arkhins.akashic.ui.screens.ContactSettingsScreen(state)
            Screen.Developer -> com.arkhins.akashic.ui.screens.DeveloperScreen(state)
            is Screen.Yggdrasil -> com.arkhins.akashic.ui.screens.YggdrasilScreen(state, screen.focus, screen.find)
            is Screen.FamilyEdit -> com.arkhins.akashic.ui.screens.FamilyEditScreen(state, screen.id, screen.base, screen.how)
            Screen.Keep -> com.arkhins.akashic.ui.screens.KeepScreen(state)
            is Screen.PrintIds -> com.arkhins.akashic.ui.screens.PrintScreen(state, screen.start)
            is Screen.ApiKeyEdit -> ApiKeyEditScreen(state, screen.id, screen.projectId, screen.kind, screen.repo)
            is Screen.ProjectView -> ProjectViewScreen(state, screen.id)
            is Screen.ProjectMap -> com.arkhins.akashic.ui.screens.ProjectMapScreen(state, screen.id)
            is Screen.RepoView -> com.arkhins.akashic.ui.screens.RepoViewScreen(state, screen.projectId, screen.repo)
            is Screen.ProjectEdit -> ProjectEditScreen(state, screen.id)
            Screen.Backup -> BackupScreen(state)
            Screen.ExportPasswords -> com.arkhins.akashic.ui.screens.ExportPasswordsScreen(state)
            Screen.ExportCodes -> com.arkhins.akashic.ui.screens.ExportCodesScreen(state)
            is Screen.KeystoreView -> KeystoreViewScreen(state, screen.id)
            is Screen.Category -> com.arkhins.akashic.ui.screens.CategoryScreen(state, screen.kind, screen.filter)
            Screen.GitHub -> com.arkhins.akashic.ui.screens.GitHubScreen(state)
            Screen.GitHubImport -> com.arkhins.akashic.ui.screens.GitHubImportScreen(state)
            Screen.GitHubRepos -> com.arkhins.akashic.ui.screens.GitHubReposScreen(state)
            Screen.Vercel -> com.arkhins.akashic.ui.screens.VercelScreen(state)
            is Screen.VercelProjectView -> com.arkhins.akashic.ui.screens.VercelProjectScreen(state, screen.id, screen.name)
            Screen.Neon -> com.arkhins.akashic.ui.screens.NeonScreen(state)
            is Screen.NeonProjectView -> com.arkhins.akashic.ui.screens.NeonProjectScreen(state, screen.id, screen.name)
            Screen.Supabase -> com.arkhins.akashic.ui.screens.SupabaseScreen(state)
            Screen.Cloudflare -> com.arkhins.akashic.ui.screens.CloudflareScreen(state)
            Screen.Netlify -> com.arkhins.akashic.ui.screens.NetlifyScreen(state)
            Screen.Aws -> com.arkhins.akashic.ui.screens.AwsScreen(state)
            is Screen.AwsList -> com.arkhins.akashic.ui.screens.AwsListScreen(state, screen.list, screen.region, screen.account)
            is Screen.AwsRow -> com.arkhins.akashic.ui.screens.AwsRowScreen(state, screen.list, screen.key, screen.title, screen.region, screen.account)
            is Screen.AwsBucket -> com.arkhins.akashic.ui.screens.AwsBucketScreen(state, screen.bucket, screen.prefix, screen.region, screen.account)
            is Screen.NetlifySite -> com.arkhins.akashic.ui.screens.NetlifySiteScreen(state, screen.id, screen.name)
            Screen.Firebase -> com.arkhins.akashic.ui.screens.FirebaseScreen(state)
            is Screen.FirebaseProject -> com.arkhins.akashic.ui.screens.FirebaseProjectScreen(state, screen.id, screen.name)
            is Screen.CloudflareZone -> com.arkhins.akashic.ui.screens.CloudflareZoneScreen(state, screen.accountId, screen.zoneId, screen.name)
            is Screen.CloudflarePages -> com.arkhins.akashic.ui.screens.CloudflarePagesScreen(state, screen.accountId, screen.name)
            is Screen.CloudflareWorker -> com.arkhins.akashic.ui.screens.CloudflareWorkerScreen(state, screen.accountId, screen.name)
            is Screen.CloudflareBucket -> com.arkhins.akashic.ui.screens.CloudflareBucketScreen(state, screen.accountId, screen.bucket, screen.prefix)
            is Screen.CloudflareD1 -> com.arkhins.akashic.ui.screens.CloudflareD1Screen(state, screen.accountId, screen.id, screen.name)
            is Screen.CloudflareD1Table -> com.arkhins.akashic.ui.screens.CloudflareD1TableScreen(state, screen.accountId, screen.dbId, screen.dbName, screen.table)
            is Screen.CloudflareKv -> com.arkhins.akashic.ui.screens.CloudflareKvScreen(state, screen.accountId, screen.id, screen.title)
            is Screen.SupabaseProjectView -> com.arkhins.akashic.ui.screens.SupabaseProjectScreen(state, screen.ref, screen.name)
            is Screen.DbTableView -> com.arkhins.akashic.ui.screens.DbTableScreen(state, screen.source, screen.where, screen.schema, screen.table)
            is Screen.DbBucketView -> com.arkhins.akashic.ui.screens.DbBucketScreen(state, screen.ref, screen.bucket, screen.name, screen.public)
            is Screen.GitHubRepoView -> com.arkhins.akashic.ui.screens.GitHubRepoScreen(state, screen.fullName)
            Screen.GitHubKeys -> com.arkhins.akashic.ui.screens.GitHubKeysScreen(state)
            Screen.Checkup -> com.arkhins.akashic.ui.screens.CheckupScreen(state)
            Screen.CheckupIgnored -> com.arkhins.akashic.ui.screens.CheckupIgnoredScreen(state)
            Screen.Links -> com.arkhins.akashic.ui.screens.LinksScreen(state)
            Screen.Notifications -> com.arkhins.akashic.ui.screens.NotificationsScreen(state)
            Screen.Autofill -> com.arkhins.akashic.ui.screens.AutofillScreen(state)
            Screen.Guide -> com.arkhins.akashic.ui.screens.GuideScreen(state)
            Screen.Faq -> com.arkhins.akashic.ui.screens.FaqScreen(state)
            Screen.Feedback -> com.arkhins.akashic.ui.screens.FeedbackScreen(state)
            Screen.WebsiteIcons -> com.arkhins.akashic.ui.screens.SiteIconsScreen(state)
            Screen.Tokens -> com.arkhins.akashic.ui.screens.TokensScreen(state)
            Screen.Codec -> com.arkhins.akashic.ui.screens.CodecScreen(state)
            Screen.Motion -> com.arkhins.akashic.ui.screens.MotionScreen(state)
            Screen.SkyTime -> com.arkhins.akashic.ui.screens.SkyTimeScreen(state)
            is Screen.KeyMapView -> com.arkhins.akashic.ui.screens.KeyMapScreen(state, screen.ids, screen.title, screen.projectId)
        }
          }
          }
        }
    // One compare pull-up for every page: a tile or a set asks for it by the set's ID.
    state.comparing?.let { id -> com.arkhins.akashic.ui.screens.CompareSheet(state, id) { state.comparing = null } }
    // And one that asks how a service comes into a project.
    state.attaching?.let { ask -> com.arkhins.akashic.ui.screens.AttachSheet(state, ask) { state.attaching = null } }
    // And Akashic's own photo picker, for whatever page asked for a photo.
    state.platform.photos?.let { lib ->
        val ask by lib.asking.collectAsState()
        ask?.let { com.arkhins.akashic.ui.components.PhotoSheet(lib, it) }
    }
}

/** Window width from which the sidebar stays beside every page. */
private val SIDEBAR_FROM = 900.dp

/** True inside the content area when the sidebar is showing: pages may use more width. */
val LocalSideBar = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * The sidebar on a computer: the app, the four tabs, the places opened most, then sync and Lock at
 * the foot. Every row names its keyboard shortcut.
 */
@Composable
private fun SideBar(state: AppState) {
    val c = MaterialTheme.colorScheme
    val sync by state.sync.state.collectAsState()
    val account by state.account.state.collectAsState()
    val onTabRoot = state.top == Screen.Tabs
    Row(Modifier.fillMaxHeight()) {
        Column(
            Modifier.width(244.dp).fillMaxHeight().background(com.arkhins.akashic.ui.components.cardColor())
                .padding(horizontal = 12.dp, vertical = 18.dp),
        ) {
          Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(start = 8.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                VaultMark(38.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Akashic", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                    Text("Codes and secrets", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
            Tab.entries.forEachIndexed { i, t ->
                SideRow(t.icon(), t.label, "Ctrl ${i + 1}", on = state.tab == t, strong = onTabRoot) {
                    if (state.tab == t) state.toTabRoot() else state.tab = t
                }
            }
            Text(
                "GO TO", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp)),
                color = c.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp, top = 22.dp, bottom = 6.dp),
            )
            SideRow(Icons.Rounded.Notifications, "Notifications", if (state.unread > 0) "${state.unread} new" else null, badge = state.unread > 0) { state.openAlert("notifications") }
            SideRow(Icons.Rounded.HealthAndSafety, "Checkup") { state.openAlert("checkup") }
            SideRow(Icons.Rounded.SaveAlt, "Backup") { state.openAlert("backup") }
          }
            Spacer(Modifier.height(8.dp))
            val (cloudIcon, cloudLine) = when {
                account !is com.arkhins.akashic.sync.AccountState.SignedIn -> Icons.Rounded.CloudOff to "Sync is off"
                else -> when (val s = sync) {
                    is com.arkhins.akashic.sync.SyncState.Synced -> Icons.Rounded.CloudDone to "Synced ${com.arkhins.akashic.ui.screens.ago(s.at)}"
                    com.arkhins.akashic.sync.SyncState.Working -> Icons.Rounded.CloudSync to "Syncing…"
                    is com.arkhins.akashic.sync.SyncState.Failed -> Icons.Rounded.CloudOff to "Sync stopped"
                    is com.arkhins.akashic.sync.SyncState.OtherVault -> Icons.Rounded.CloudSync to "Another vault in the cloud"
                    com.arkhins.akashic.sync.SyncState.Off -> Icons.Rounded.CloudQueue to "Waiting for email"
                }
            }
            SideRow(cloudIcon, cloudLine, quiet = true) { state.openAlert("account") }
            SideRow(Icons.Rounded.Lock, "Lock", "Ctrl L") { state.lockNow() }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.outlineVariant.copy(alpha = 0.6f)))
    }
}

/** One sidebar row: an icon, its name, and a quiet hint (a shortcut or a count) at the end. */
@Composable
private fun SideRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    hint: String? = null,
    on: Boolean = false,
    strong: Boolean = true,
    badge: Boolean = false,
    quiet: Boolean = false,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    // The current tab is filled on its own page and only outlined once a page is opened over it.
    val fill = when { on && strong -> c.primaryContainer; on -> c.primaryContainer.copy(alpha = 0.45f); else -> androidx.compose.ui.graphics.Color.Transparent }
    Row(
        Modifier.fillMaxWidth().height(if (quiet) 38.dp else 44.dp).clip(RoundedCornerShape(14.dp)).background(fill)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(if (quiet) 18.dp else 21.dp), tint = if (on) c.primary else c.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Text(
            label, style = if (quiet) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = if (quiet) c.onSurfaceVariant else c.onSurface, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (hint != null) {
            Text(
                hint, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                color = if (badge) c.onError else c.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = if (badge) Modifier.clip(RoundedCornerShape(50)).background(c.error).padding(horizontal = 7.dp, vertical = 1.dp) else Modifier,
            )
        }
    }
}

/** Keyboard shortcuts on a computer: Ctrl 1–4 for the tabs, Ctrl L to lock, Alt ← to go back. */
private fun AppState.shortcut(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (e.isAltPressed && e.key == Key.DirectionLeft) return pop()
    if (!e.isCtrlPressed) return false
    val t = when (e.key) { Key.One -> Tab.HOME; Key.Two -> Tab.CODES; Key.Three -> Tab.VAULT; Key.Four -> Tab.YOU; else -> null }
    if (t != null) { if (tab == t) toTabRoot() else tab = t; return true }
    if (e.key == Key.L) { lock(); return true }
    return false
}

@Composable
private fun TabsScaffold(state: AppState) {
    if (LocalSideBar.current) { TabContent(state); return }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(
                    Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing),
                    containerColor = com.arkhins.akashic.ui.components.cardColor(),
                    header = {
                        Spacer(Modifier.height(20.dp))
                        VaultMark(44.dp)
                        Text("Akashic", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(20.dp))
                    },
                ) {
                    Tab.entries.forEach { t ->
                        NavigationRailItem(
                            selected = state.tab == t,
                            onClick = { state.tab = t },
                            icon = { Icon(t.icon(), null) },
                            label = { Text(t.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { state.lockNow() }) { Icon(Icons.Rounded.Lock, "Lock now", tint = MaterialTheme.colorScheme.primary) }
                    Spacer(Modifier.height(16.dp))
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { TabContent(state) }
            }
        } else {
            // The tab bar floats over the page (see FloatingBar).
            TabContent(state)
        }
    }
}

@Composable
private fun TabContent(state: AppState) {
    // Each tab keeps its own scroll while another is on show.
    val tabs = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    tabs.SaveableStateProvider(state.tab.name) {
        when (state.tab) {
            Tab.HOME -> com.arkhins.akashic.ui.screens.HomeTab(state)
            Tab.CODES -> CodesTab(state)
            Tab.VAULT -> com.arkhins.akashic.ui.screens.VaultTab(state)
            Tab.YOU -> YouTab(state)
        }
    }
}

internal fun Tab.icon() = when (this) {
    Tab.HOME -> Icons.Rounded.Home
    Tab.CODES -> Icons.Rounded.Shield
    Tab.VAULT -> Icons.Rounded.GridView
    Tab.YOU -> Icons.Rounded.AccountCircle
}

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
