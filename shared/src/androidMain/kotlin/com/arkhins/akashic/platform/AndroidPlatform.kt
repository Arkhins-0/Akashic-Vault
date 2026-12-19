package com.arkhins.akashic.platform

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.File

/** What the platform needs from the running activity: pickers and a host for the fingerprint prompt. */
interface ActivityHost {
    val activity: FragmentActivity
    fun pickImage(onResult: (Uri?) -> Unit)
    /** [anyType]: any file (keystores have no agreed MIME type); otherwise text, CSV and JSON. */
    fun openDocument(anyType: Boolean, onResult: (Uri?) -> Unit)
    /** [binary]: saved as application/octet-stream; otherwise text/plain. */
    fun createDocument(name: String, binary: Boolean, onResult: (Uri?) -> Unit)
    /** Shows another app's screen (Google's consent) and hands back what it returned; null when closed. */
    fun startIntentSender(sender: android.content.IntentSender, onResult: (android.content.Intent?) -> Unit)
    /** Asks for a runtime permission ([name], e.g. POST_NOTIFICATIONS) and says whether it was given. */
    fun requestPermission(name: String, onResult: (Boolean) -> Unit)
    /** Asks for several runtime permissions in one box (photos: all, or a chosen few); called back when it closes. */
    fun requestPermissions(names: Array<String>, onResult: () -> Unit) = onResult()
    /** Opens the camera app to take one photo into [uri]; says whether one was taken. */
    fun takePicture(uri: Uri, onResult: (Boolean) -> Unit) = onResult(false)
}

/** The notification channel alerts post to. */
const val ALERTS_CHANNEL = "alerts"

/** The intent extra a notification's tap carries: the page to open (an [com.arkhins.akashic.ui.Alert]'s open). */
const val EXTRA_OPEN = "akashic.open"

class AndroidPlatform(private val context: Context) : Platform {

    /** Set by the activity in onCreate, cleared in onDestroy. */
    var host: ActivityHost? = null

    /** True while a picker or permission screen of another app is in front, so leaving for it doesn't lock the vault. */
    @Volatile var externalScreenOpen = false

    override val name = "phone"

    override val debugBuild = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override val files: FileStore = JvmFileStore(File(context.filesDir, "vault"))

    override val http: com.arkhins.akashic.sync.Http = com.arkhins.akashic.sync.JvmHttp

    // Google's account picker through Credential Manager. It shows over the app, so it doesn't count
    // as leaving it for the auto-lock.
    override val googleSignIn: (suspend (String) -> String?)? = { clientId ->
        val act = host?.activity ?: error("No screen to show Google's sign-in on")
        val option = com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(clientId).build()
        val request = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build()
        externalScreenOpen = true
        try {
            val result = androidx.credentials.CredentialManager.create(act).getCredential(act, request)
            val c = result.credential
            if (c is androidx.credentials.CustomCredential &&
                c.type == com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(c.data).idToken
            else null
        } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
            null
        } finally {
            externalScreenOpen = false
        }
    }

    // An access token for Google APIs (Firebase, read only) through Google's authorization screen.
    // Quiet when Google already said yes; [ask] shows the consent screen when it hasn't.
    override val googleAccess: (suspend (List<String>, Boolean, String?) -> String?)? = access@{ scopes, ask, account ->
        val act = host?.activity ?: error("No screen to show Google's sign-in on")
        // "" asks which of the device's Google accounts to use; an email reads as that account.
        val email = if (account == "") (if (ask) chooseGoogleAccount() else null) ?: return@access null else account
        val request = com.google.android.gms.auth.api.identity.AuthorizationRequest.builder()
            .setRequestedScopes(scopes.map { com.google.android.gms.common.api.Scope(it) })
            .apply { if (!email.isNullOrBlank()) setAccount(android.accounts.Account(email, "com.google")) }
            .build()
        val client = com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(act)
        val result = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            client.authorize(request)
                .addOnSuccessListener { cont.resumeWith(Result.success(it)) }
                .addOnFailureListener { cont.resumeWith(Result.failure(it)) }
        }
        if (!result.hasResolution()) return@access result.accessToken
        if (!ask) return@access null
        val sender = result.pendingIntent?.intentSender ?: return@access null
        val h = host ?: return@access null
        externalScreenOpen = true
        try {
            val data = kotlinx.coroutines.suspendCancellableCoroutine<android.content.Intent?> { cont -> h.startIntentSender(sender) { cont.resumeWith(Result.success(it)) } }
                ?: return@access null
            try {
                client.getAuthorizationResultFromIntent(data).accessToken
            } catch (e: com.google.android.gms.common.api.ApiException) {
                when {
                    e.statusCode == com.google.android.gms.common.api.CommonStatusCodes.CANCELED -> null
                    // Google doesn't know this package with this signing key: say which, so it can be added.
                    "UNREGISTERED_ON_API_CONSOLE" in (e.message ?: "") || e.statusCode == com.google.android.gms.common.api.CommonStatusCodes.DEVELOPER_ERROR ->
                        throw com.arkhins.akashic.sync.GoogleAppUnknown(context.packageName, signingSha1())
                    else -> throw IllegalStateException("Google said no (${e.statusCode}). Try again in a moment.")
                }
            }
        } finally {
            externalScreenOpen = false
        }
    }

    /** Android's own list of the Google accounts on the device; the one picked, or null when closed. */
    private suspend fun chooseGoogleAccount(): String? {
        val h = host ?: return null
        val pick = android.accounts.AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)
        val sender = android.app.PendingIntent.getActivity(context, 7, pick, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT).intentSender
        externalScreenOpen = true
        try {
            val data = kotlinx.coroutines.suspendCancellableCoroutine<android.content.Intent?> { cont -> h.startIntentSender(sender) { cont.resumeWith(Result.success(it)) } }
            return data?.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME)?.takeIf { it.isNotBlank() }
        } finally {
            externalScreenOpen = false
        }
    }

    /** The SHA-1 of the key this copy of the app is signed with, as Google and Firebase show it. */
    private fun signingSha1(): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        val cert = info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray() ?: return@runCatching ""
        java.security.MessageDigest.getInstance("SHA-1").digest(cert).joinToString(":") { "%02X".format(it) }
    }.getOrDefault("")

    // ---- the hourly check ----

    override val deviceBox: DeviceBox = AndroidDeviceBox(context)

    /** Set by the app, which owns the worker: starts or stops the hourly wake-up. */
    var scheduleHourly: ((Boolean) -> Unit)? = null
    override val hourly: ((Boolean) -> Unit)? get() = scheduleHourly

    /** Set by the app, which owns the worker: starts or stops the birthday wake-up. */
    var scheduleBirthdays: ((Boolean) -> Unit)? = null
    override val birthdays: ((Boolean) -> Unit)? get() = scheduleBirthdays

    // ---- contacts (read only) ----

    override val readContacts: (suspend () -> List<PhoneContact>?) = read@{
        val p = android.Manifest.permission.READ_CONTACTS
        val has = { context.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (!has()) {
            val h = host ?: return@read null
            externalScreenOpen = true
            try {
                kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { cont -> h.requestPermission(p) { cont.resumeWith(Result.success(it)) } }
            } finally { externalScreenOpen = false }
            if (!has()) return@read null
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AndroidContacts.read(context) }
    }

    // ---- autofill ----

    override val passkeySettings: (() -> Unit)? = if (android.os.Build.VERSION.SDK_INT < 34) null else {
        {
            val intent = android.content.Intent("android.settings.CREDENTIAL_PROVIDER", Uri.parse("package:${context.packageName}"))
            val from = host?.activity
            runCatching { if (from != null) from.startActivity(intent) else context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .recoverCatching {
                    val plain = android.content.Intent("android.settings.CREDENTIAL_PROVIDER")
                    if (from != null) from.startActivity(plain) else context.startActivity(plain.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
        }
    }

    override val autofill: AutofillSwitch = object : AutofillSwitch {
        private val manager get() = context.getSystemService(android.view.autofill.AutofillManager::class.java)

        override fun isOn(): Boolean = runCatching { manager?.hasEnabledAutofillServices() == true }.getOrDefault(false)

        override fun turnOn(): Boolean {
            val intent = android.content.Intent(android.provider.Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:${context.packageName}"))
            val from = host?.activity
            return runCatching {
                if (from != null) from.startActivity(intent) else context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }

        override fun turnOff() { runCatching { manager?.disableAutofillServices() } }
    }

    private val background by lazy { AndroidBackground(context) { host as? android.app.Activity } }
    override val backgroundSwitches: (() -> List<BackgroundSwitch>) = { background.switches() }

    // ---- notifications ----

    /** Set by the activity: started and not stopped. */
    @Volatile var front = false
    override val inFront: Boolean get() = front

    /** The small icon notifications carry; set by the app (the shared module can't see its resources). */
    var notificationIcon: Int = 0

    override fun canNotify(): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return granted && context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
    }

    override suspend fun askToNotify(): Boolean {
        if (canNotify()) return true
        // Before Android 13 there's nothing to ask: notifications were turned off in the device settings.
        if (Build.VERSION.SDK_INT < 33) return false
        val h = host ?: return false
        externalScreenOpen = true
        try {
            kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { cont ->
                h.requestPermission(android.Manifest.permission.POST_NOTIFICATIONS) { cont.resumeWith(Result.success(it)) }
            }
        } finally { externalScreenOpen = false }
        return canNotify()
    }

    override val notify: (Int, String, String, String) -> Unit = notify@{ id, title, text, open ->
        if (!canNotify()) return@notify
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(
            android.app.NotificationChannel(ALERTS_CHANNEL, "Alerts", android.app.NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Changes on your services, sync, backups and updates" },
        )
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return@notify
        launch.putExtra(EXTRA_OPEN, open)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val tap = android.app.PendingIntent.getActivity(
            context, id, launch, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val icon = notificationIcon.takeIf { it != 0 } ?: context.applicationInfo.icon
        // On the lock screen only this shows: no names of projects or sets.
        val hidden = android.app.Notification.Builder(context, ALERTS_CHANNEL).setSmallIcon(icon)
            .setContentTitle("Akashic").setContentText("Something needs a look").build()
        val n = android.app.Notification.Builder(context, ALERTS_CHANNEL).setSmallIcon(icon)
            .setContentTitle(title).setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setContentIntent(tap).setAutoCancel(true)
            .setVisibility(android.app.Notification.VISIBILITY_PRIVATE).setPublicVersion(hidden)
            .build()
        nm.notify(id, n)
    }

    /** This package's Firebase app, with the signing certificate an Android-restricted key checks. */
    override val firebaseApp: com.arkhins.akashic.sync.FirebaseApp? by lazy {
        val sha1 = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
            val cert = info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray() ?: return@runCatching null
            java.security.MessageDigest.getInstance("SHA-1").digest(cert).joinToString("") { "%02X".format(it) }
        }.getOrNull()
        com.arkhins.akashic.sync.FirebaseApp.android(context.packageName, sha1)
    }

    override val clipboard: SecureClipboard = object : SecureClipboard {
        private val handler = Handler(Looper.getMainLooper())
        override fun copySecret(text: String, clearAfterMillis: Long) {
            val cm = context.getSystemService(ClipboardManager::class.java)
            val clip = ClipData.newPlainText("Akashic", text)
            // Keeps the value out of the clipboard preview and keyboard suggestions.
            clip.description.extras = PersistableBundle().apply {
                if (Build.VERSION.SDK_INT >= 33) putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                else putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
            cm.setPrimaryClip(clip)
            if (clearAfterMillis <= 0) return
            handler.postDelayed({
                // Android 10+ only lets the app read the clipboard while in front. If it can read it and
                // something else was copied since, leave it; otherwise clear.
                val current = runCatching { cm.primaryClip?.getItemAt(0)?.text?.toString() }.getOrNull()
                if (current == null || current == text) {
                    if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }, clearAfterMillis)
        }
    }

    override val biometrics: Biometrics = AndroidBiometrics(context) { host?.activity }

    override val qrScanner: (@Composable (onResult: (String) -> Unit, onClose: () -> Unit) -> Unit) =
        { onResult, onClose -> QrScanner(this, onResult, onClose) }

    override val scanScreen: (suspend () -> String?)? = null

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }

    override fun qrGrid(text: String): List<BooleanArray>? = qrGridOf(text)

    override val photos: PhotoLibrary by lazy { AndroidPhotos(context, this) }

    /** Akashic's own photo picker: the recent photos, or the phone's gallery app from there. */
    override fun pickQrImage(onResult: (QrResult) -> Unit) {
        photos.request(PhotoAsk("Pick the QR code") { f ->
            if (f == null) return@PhotoAsk onResult(QrResult.Cancelled)
            val bitmap = runCatching { android.graphics.BitmapFactory.decodeByteArray(f.bytes, 0, f.bytes.size) }.getOrNull()
                ?: return@PhotoAsk onResult(QrResult.NotFound)
            val image = InputImage.fromBitmap(bitmap, 0)
            barcodeScanner.process(image)
                .addOnSuccessListener { codes ->
                    val text = codes.firstNotNullOfOrNull { it.rawValue }
                    onResult(if (text != null) QrResult.Found(text) else QrResult.NotFound)
                }
                .addOnFailureListener { onResult(QrResult.NotFound) }
        })
    }

    override fun pickTextFile(onResult: (String?) -> Unit) {
        val h = host ?: return onResult(null)
        externalScreenOpen = true
        h.openDocument(anyType = false) { uri ->
            externalScreenOpen = false
            onResult(uri?.let(::readText))
        }
    }

    override fun pickFile(onResult: (PickedFile?) -> Unit) {
        val h = host ?: return onResult(null)
        externalScreenOpen = true
        h.openDocument(anyType = true) { uri ->
            externalScreenOpen = false
            onResult(uri?.let(::readFile))
        }
    }

    override val pickDate: ((Long, (Long) -> Unit) -> Unit) = pick@{ initial, onPicked ->
        val activity = host?.activity ?: return@pick
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val at = java.util.Calendar.getInstance(utc).apply { timeInMillis = if (initial > 0) initial else System.currentTimeMillis() + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) }
        android.app.DatePickerDialog(activity, { _, y, m, d ->
            com.arkhins.akashic.vault.Dates.of(y, m + 1, d)?.let(onPicked)
        }, at.get(java.util.Calendar.YEAR), at.get(java.util.Calendar.MONTH), at.get(java.util.Calendar.DAY_OF_MONTH)).show()
    }

    /** The camera app's photo is written here and read back at once; nothing stays after. */
    private val shotDir = File(context.cacheDir, "photos").apply { deleteRecursively() }

    override val takePhoto: ((onResult: (PickedFile?) -> Unit) -> Unit) = take@{ onResult ->
        val h = host ?: return@take onResult(null)
        fun shoot() {
            shotDir.deleteRecursively(); shotDir.mkdirs()
            val file = File(shotDir, "photo.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
            externalScreenOpen = true
            h.takePicture(uri) { ok ->
                externalScreenOpen = false
                val bytes = if (ok && file.length() > 0) runCatching { file.readBytes() }.getOrNull() else null
                shotDir.deleteRecursively()
                onResult(bytes?.let { PickedFile("photo.jpg", it) })
            }
        }
        // The app asks for the camera (for scanning), so Android lets its camera app run only once that is given.
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) shoot()
        else {
            externalScreenOpen = true
            h.requestPermission(android.Manifest.permission.CAMERA) { ok -> externalScreenOpen = false; if (ok) shoot() else onResult(null) }
        }
    }

    /** A photo from the camera runs to several megabytes, well past what a keystore may be. */
    override fun pickPicture(onResult: (PickedFile?) -> Unit) = photos.request(PhotoAsk("Photos", onResult))

    /** The phone's own gallery app (Xiaomi's, Samsung's), for a photo the picker doesn't show. */
    fun pickFromGalleryApp(onResult: (PickedFile?) -> Unit) {
        val h = host ?: return onResult(null)
        externalScreenOpen = true
        h.pickImage { uri ->
            externalScreenOpen = false
            onResult(uri?.let { readFile(it, maxPicture) })
        }
    }

    override val hasGallery: Boolean get() = true

    /** The file manager, for a picture that isn't in the gallery: an SVG, or a PDF of a document. */
    override fun pickPictureFile(onResult: (PickedFile?) -> Unit) {
        val h = host ?: return onResult(null)
        externalScreenOpen = true
        h.openDocument(anyType = true) { uri ->
            externalScreenOpen = false
            onResult(uri?.let { readFile(it, maxPicture) })
        }
    }

    /** Files larger than this aren't keystores; refusing them keeps a wrong pick from filling memory. */
    private val maxFile = 1 shl 20
    private val maxPicture = 24 shl 20

    fun readFile(uri: Uri, max: Int = maxFile): PickedFile? = runCatching {
        val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "keystore"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > max) return@runCatching null
            }
            out.toByteArray()
        } ?: return@runCatching null
        PickedFile(name, bytes)
    }.getOrNull()

    /** Files handed to another app live here only until the next share or the next app start. */
    private val shareDir = File(context.cacheDir, "shared").apply { deleteRecursively() }

    override val shareText: (String, String) -> Unit = { title, text ->
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, title)
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        val chooser = android.content.Intent.createChooser(send, title)
        val activity = host?.activity
        sharing = true
        runCatching {
            if (activity != null) activity.startActivity(chooser)
            else context.startActivity(chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override val shareFile: (String, ByteArray) -> Unit = { name, bytes ->
        shareDir.deleteRecursively()
        shareDir.mkdirs()
        val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "file" }
        val file = File(shareDir, safe).apply { writeBytes(bytes) }
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newRawUri(safe, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = android.content.Intent.createChooser(send, safe)
        val activity = host?.activity
        // The share sheet is our own screen; leaving for it doesn't lock the vault. The activity clears this on resume.
        sharing = true
        if (activity != null) activity.startActivity(chooser)
        else context.startActivity(chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override val openFile: (String, ByteArray, String) -> Unit = { name, bytes, mime ->
        shareDir.deleteRecursively()
        shareDir.mkdirs()
        val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "file" }
        val file = File(shareDir, safe).apply { writeBytes(bytes) }
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val view = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            clipData = android.content.ClipData.newRawUri(safe, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // Always ask which app, so a PDF can go to any PDF app on the phone.
        val chooser = android.content.Intent.createChooser(view, "Open $safe with")
        val activity = host?.activity
        // The other app is a step of our own; going to it doesn't lock the vault. The activity clears this on resume.
        sharing = true
        runCatching {
            if (activity != null) activity.startActivity(chooser)
            else context.startActivity(chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override val printPdf: (String, ByteArray) -> Unit = { name, bytes ->
        val activity = host?.activity
        if (activity != null) {
            val printing = activity.getSystemService(Context.PRINT_SERVICE) as android.print.PrintManager
            // Android's print screen is a step of our own; going to it doesn't lock the vault.
            sharing = true
            printing.print(name, object : android.print.PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: android.print.PrintAttributes?, newAttributes: android.print.PrintAttributes,
                    cancel: android.os.CancellationSignal?, callback: LayoutResultCallback, extras: android.os.Bundle?,
                ) {
                    if (cancel?.isCanceled == true) { callback.onLayoutCancelled(); return }
                    callback.onLayoutFinished(
                        android.print.PrintDocumentInfo.Builder(name).setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true,
                    )
                }

                override fun onWrite(
                    pages: Array<out android.print.PageRange>, destination: android.os.ParcelFileDescriptor,
                    cancel: android.os.CancellationSignal?, callback: WriteResultCallback,
                ) {
                    runCatching { java.io.FileOutputStream(destination.fileDescriptor).use { it.write(bytes) } }
                        .onSuccess { callback.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES)) }
                        .onFailure { callback.onWriteFailed(it.message) }
                }
            }, android.print.PrintAttributes.Builder().setMediaSize(android.print.PrintAttributes.MediaSize.ISO_A4).build())
        }
    }

    /** True from opening the share sheet until the app is back in front. */
    @Volatile var sharing = false

    override fun pickBigFile(onResult: (BigFileIn?) -> Unit) {
        val h = host ?: return onResult(null)
        externalScreenOpen = true
        h.openDocument(anyType = true) { uri ->
            externalScreenOpen = false
            onResult(uri?.let { u ->
                runCatching {
                    var name = "source.zip"
                    var size = -1L
                    context.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            c.getString(0)?.let { name = it }
                            if (!c.isNull(1)) size = c.getLong(1)
                        }
                    }
                    val input = context.contentResolver.openInputStream(u) ?: return@runCatching null
                    object : BigFileIn {
                        override val name = name
                        override val size = size
                        override fun read(buf: ByteArray) = fillFrom(buf) { b, off, len -> input.read(b, off, len) }
                        override fun close() = input.close()
                    }
                }.getOrNull()
            })
        }
    }

    override fun saveBigFile(suggestedName: String, onResult: (BigFileOut?) -> Unit) {
        val h = host ?: return onResult(null)
        externalScreenOpen = true
        h.createDocument(suggestedName, binary = true) { uri ->
            externalScreenOpen = false
            onResult(uri?.let { u ->
                runCatching {
                    val out = context.contentResolver.openOutputStream(u, "wt") ?: return@runCatching null
                    object : BigFileOut {
                        override fun write(bytes: ByteArray) = out.write(bytes)
                        override fun close() = out.close()
                        override fun discard() {
                            runCatching { out.close() }
                            runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, u) }
                        }
                    }
                }.getOrNull()
            })
        }
    }

    override fun saveFile(suggestedName: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {
        val h = host ?: return onResult(false)
        externalScreenOpen = true
        h.createDocument(suggestedName, binary = true) { uri ->
            externalScreenOpen = false
            onResult(uri != null && runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null
            }.getOrDefault(false))
        }
    }

    fun readText(uri: Uri): String? =
        runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()

    override fun saveTextFile(suggestedName: String, text: String, onResult: (Boolean) -> Unit) {
        val h = host ?: return onResult(false)
        externalScreenOpen = true
        // Saved as binary: as text/plain, Android adds ".txt" to names like ".env.staging".
        h.createDocument(suggestedName, binary = true) { uri ->
            externalScreenOpen = false
            onResult(uri != null && runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) } != null
            }.getOrDefault(false))
        }
    }

    override val dynamicColors: (@Composable (dark: Boolean) -> ColorScheme)? =
        if (Build.VERSION.SDK_INT >= 31) { dark ->
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else null
}
