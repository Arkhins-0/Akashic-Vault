package com.arkhins.akashic.android

import android.app.Application
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import com.arkhins.akashic.BuildConfig
import com.arkhins.akashic.R
import com.arkhins.akashic.android.update.AndroidUpdater
import com.arkhins.akashic.update.AppChannel
import com.arkhins.akashic.update.AppInfo
import com.arkhins.akashic.update.AppUpdates
import com.arkhins.akashic.platform.ActivityHost
import com.arkhins.akashic.platform.AndroidPlatform
import com.arkhins.akashic.ui.AkashicApp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.screens.checkForUpdates
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import com.arkhins.akashic.android.autofill.LockedFill
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Holds the app state for the whole process, so the vault stays unlocked across activity restarts. */
class AkashicApplication : Application() {
    val platform by lazy { AndroidPlatform(this) }
    val state by lazy { AppState(platform) }
    val updater by lazy { AndroidUpdater(this) }

    override fun onCreate() {
        super.onCreate()
        AppInfo.version = BuildConfig.VERSION_NAME.substringBefore('-').substringBefore('+')
        AppInfo.build = BuildConfig.VERSION_NAME.substringAfter('+', "")
        AppInfo.channel = AppChannel.fromPackageName(packageName)
        platform.notificationIcon = R.drawable.ic_notification
        platform.scheduleHourly = { on -> HourlyWorker.schedule(this, on) }
        // The wake-up follows the switch, also after an update put a new app in place.
        if (state.settings.state.value.backgroundChecks) HourlyWorker.schedule(this, true)
        platform.scheduleBirthdays = { on -> BirthdayWorker.schedule(this, on) }
        if (state.settings.state.value.birthdayReminders) BirthdayWorker.schedule(this, true)
        keepLockedFill()
    }

    /**
     * "Fill while locked": the sealed copy of the logins follows them while the vault is open, and
     * goes as soon as the switch is turned off. A lock clears the logins in memory first: the pause
     * lets that settle, so a locking vault never writes an empty copy.
     */
    private fun keepLockedFill() {
        val app = this
        MainScope().launch {
            combine(state.vault.unlocked, state.vault.logins, state.settings.state.map { it.fillWhileLocked }.distinctUntilChanged()) { _, _, on -> on }
                .collectLatest { on ->
                    if (!on) { withContext(Dispatchers.IO) { LockedFill.clear(app) }; return@collectLatest }
                    delay(400)
                    if (!state.vault.unlocked.value) return@collectLatest
                    val logins = state.vault.logins.value
                    withContext(Dispatchers.IO) { LockedFill.write(app, logins) }
                }
        }
    }
}

class MainActivity : FragmentActivity(), ActivityHost {

    private val app get() = application as AkashicApplication

    private var imageCallback: ((Uri?) -> Unit)? = null
    private var documentCallback: ((Uri?) -> Unit)? = null
    private var createCallback: ((Uri?) -> Unit)? = null
    private lateinit var documentCreator: ActivityResultLauncher<String>
    private lateinit var binaryCreator: ActivityResultLauncher<String>
    private var senderCallback: ((Intent?) -> Unit)? = null
    private lateinit var senderLauncher: ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>
    private var permissionCallback: ((Boolean) -> Unit)? = null
    private var photoCallback: ((Boolean) -> Unit)? = null
    private lateinit var photoTaker: ActivityResultLauncher<Uri>
    private lateinit var permissionLauncher: ActivityResultLauncher<String>
    private var permissionsCallback: (() -> Unit)? = null
    private lateinit var permissionsLauncher: ActivityResultLauncher<Array<String>>

    /** The screen a file pick started from, kept in the saved state in case Android stops the app meanwhile. */
    private var pickKey: String? = null

    private lateinit var imagePicker: ActivityResultLauncher<PickVisualMediaRequest>
    private lateinit var galleryPicker: ActivityResultLauncher<Intent>
    private lateinit var documentPicker: ActivityResultLauncher<Array<String>>

    override val activity: FragmentActivity get() = this

    /** For the "Checking…" and result messages of a check started from the icon's long-press menu. */
    private val ui = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pickKey = savedInstanceState?.getString(PICK_KEY)

        // No screenshots, screen recording or recent-apps preview of the vault in the release.
        // The alpha and the beta allow them, so screens can be checked and shown while testing.
        if (BuildConfig.BLOCK_SCREENSHOTS) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }

        imagePicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            imageCallback?.invoke(uri); imageCallback = null
        }
        galleryPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            imageCallback?.invoke(result.data?.data); imageCallback = null
        }
        documentPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val callback = documentCallback
            val key = pickKey
            documentCallback = null; pickKey = null
            when {
                callback != null -> callback(uri)
                // The process was restarted while the picker was open: the screen's callback is gone.
                key != null && uri != null -> app.platform.readFile(uri)?.let { app.state.restorePick(key, it) }
            }
        }

        documentCreator = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            createCallback?.invoke(uri); createCallback = null
        }
        binaryCreator = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            createCallback?.invoke(uri); createCallback = null
        }

        senderLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            // A screen that failed still sends back why (Google puts its status in the data), so pass it on.
            senderCallback?.invoke(r.data); senderCallback = null
        }

        photoTaker = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            photoCallback?.invoke(ok); photoCallback = null
        }
        permissionsLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            permissionsCallback?.invoke(); permissionsCallback = null
        }
        permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            permissionCallback?.invoke(ok); permissionCallback = null
        }

        app.platform.host = this
        app.updater.activity = this
        AppUpdates.updater = app.updater
        if (savedInstanceState == null) {
            // From the icon's long-press menu: check now and say what was found; otherwise the quiet check.
            if (intent?.action == ACTION_CHECK_UPDATES) checkFromShortcut() else app.updater.check()
            openFromNotification(intent)
        }
        addShortcuts()
        // Android's boot screen plays the icon drawing itself in and leaves with its own fade once the
        // app has drawn, as Nihonjo starts: no code of ours, and no intro holding the app back.
        setContent { AkashicApp(app.state) }
    }

    /*
     * Auto-lock: the app counts as left when the user presses Home or opens Recents (onUserLeaveHint),
     * when the screen turns off, or when the activity stops. onStop alone isn't enough: MIUI can delay
     * it by seconds, so a quick round trip through the launcher never registered.
     * Our own pickers and the camera permission screen don't count.
     */
    private fun left() {
        if (!isChangingConfigurations && !app.platform.externalScreenOpen && !app.platform.sharing) app.state.onBackground()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        left()
    }

    override fun onPause() {
        super.onPause()
        val power = getSystemService(android.os.PowerManager::class.java)
        if (!power.isInteractive) left()
    }

    override fun onStart() {
        super.onStart()
        app.platform.front = true
    }

    override fun onStop() {
        super.onStop()
        app.platform.front = false
        left()
    }

    override fun onResume() {
        super.onResume()
        app.platform.sharing = false
        app.state.onForeground()
        app.updater.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_CHECK_UPDATES) checkFromShortcut()
        openFromNotification(intent)
    }

    /** A tapped notification: open the page it's about, after unlock when the vault is locked. */
    private fun openFromNotification(intent: Intent?) {
        val open = intent?.getStringExtra(com.arkhins.akashic.platform.EXTRA_OPEN) ?: return
        intent.removeExtra(com.arkhins.akashic.platform.EXTRA_OPEN)
        app.state.openAlert(open)
    }

    private fun checkFromShortcut() = checkForUpdates(app.state, ui) {}

    /** Long-press the app icon: "Check for updates", straight to the check without opening You. */
    private fun addShortcuts() {
        runCatching {
            val shortcut = ShortcutInfo.Builder(this, "check-updates")
                .setShortLabel("Check for updates")
                .setLongLabel("Check for updates")
                .setIcon(Icon.createWithResource(this, com.arkhins.akashic.R.mipmap.ic_shortcut_update))
                .setIntent(Intent(this, MainActivity::class.java).setAction(ACTION_CHECK_UPDATES))
                .build()
            getSystemService(ShortcutManager::class.java)?.dynamicShortcuts = listOf(shortcut)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pickKey?.let { outState.putString(PICK_KEY, it) }
    }

    override fun onDestroy() {
        if (app.platform.host === this) app.platform.host = null
        if (app.updater.activity === this) app.updater.activity = null
        ui.cancel()
        super.onDestroy()
    }

    override fun pickImage(onResult: (Uri?) -> Unit) {
        imageCallback = onResult
        val photos = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        // The phone's own gallery app (Xiaomi's Gallery, Samsung's...), not Google's photo picker or Google Photos.
        // Only when there is no gallery does the photo picker open.
        val pick = Intent(Intent.ACTION_PICK).setDataAndType(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
        val gallery = ownGallery(pick)
        if (gallery == null) { imagePicker.launch(photos); return }
        runCatching { galleryPicker.launch(pick.setPackage(gallery)) }.onFailure { imagePicker.launch(photos) }
    }

    /** The gallery app that came with the phone: a system app that picks images, never Google Photos; else any other gallery. */
    private fun ownGallery(pick: Intent): String? {
        val found = runCatching { packageManager.queryIntentActivities(pick, 0) }.getOrDefault(emptyList())
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName != "com.google.android.apps.photos" && it.packageName != "com.google.android.providers.media.module" && !it.packageName.endsWith(".photopicker") }
        return (found.firstOrNull { it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 } ?: found.firstOrNull())?.packageName
    }

    override fun startIntentSender(sender: android.content.IntentSender, onResult: (Intent?) -> Unit) {
        senderCallback = onResult
        senderLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(sender).build())
    }

    override fun takePicture(uri: Uri, onResult: (Boolean) -> Unit) {
        photoCallback = onResult
        runCatching { photoTaker.launch(uri) }.onFailure { photoCallback = null; onResult(false) }
    }

    override fun requestPermissions(names: Array<String>, onResult: () -> Unit) {
        permissionsCallback = onResult
        runCatching { permissionsLauncher.launch(names) }.onFailure { permissionsCallback = null; onResult() }
    }

    override fun requestPermission(name: String, onResult: (Boolean) -> Unit) {
        permissionCallback = onResult
        permissionLauncher.launch(name)
    }

    override fun createDocument(name: String, binary: Boolean, onResult: (Uri?) -> Unit) {
        createCallback = onResult
        (if (binary) binaryCreator else documentCreator).launch(name)
    }

    override fun openDocument(anyType: Boolean, onResult: (Uri?) -> Unit) {
        documentCallback = onResult
        pickKey = app.state.pickKey()
        documentPicker.launch(
            if (anyType) arrayOf("*/*")
            // The XML kinds are for an iOS app's GoogleService-Info.plist.
            else arrayOf("application/json", "text/plain", "text/*", "text/csv", "text/comma-separated-values", "application/octet-stream", "application/xml", "application/x-plist")
        )
    }

    private companion object {
        const val PICK_KEY = "akashic.pick"
        const val ACTION_CHECK_UPDATES = "com.arkhins.akashic.CHECK_UPDATES"
    }
}
