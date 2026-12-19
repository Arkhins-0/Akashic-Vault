package com.arkhins.akashic.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** Reads and writes the app's two files. Writes replace the file in one step. */
interface FileStore {
    fun read(name: String): String?
    fun write(name: String, text: String)
    fun delete(name: String)
}

/**
 * A small box outside the vault lock, for what the hourly check needs while the vault is locked.
 * What is written is sealed by a key the device's secure hardware keeps, so it can't be read off
 * the device; writing null deletes it.
 */
interface DeviceBox {
    fun read(): String?
    fun write(text: String?)
}

interface SecureClipboard {
    /** Copies [text] marked as sensitive and clears it after [clearAfterMillis] if it's still there. */
    /** Copies [text] marked as sensitive, and clears it after [clearAfterMillis] if it's still there; 0 or less never clears. */
    fun copySecret(text: String, clearAfterMillis: Long = 30_000)
}

/** Fingerprint / face unlock that keeps the vault key behind the Android Keystore. */
interface Biometrics {
    /** The device has strong biometrics set up. */
    fun canUse(): Boolean
    /** A wrapped vault key is stored. */
    fun isOn(): Boolean
    /** Asks for a fingerprint, then stores [vaultKey] wrapped by a key only a fingerprint can release. */
    suspend fun turnOn(vaultKey: ByteArray): Boolean
    /** Asks for a fingerprint and returns the vault key, or null if cancelled or no longer valid. */
    suspend fun unlock(): ByteArray?
    fun turnOff()
}

/** Whether Akashic is the device's autofill app: the one Android asks for a login where an app or a site wants a sign-in. */
interface AutofillSwitch {
    fun isOn(): Boolean
    /** Opens Android's own page for choosing the autofill app. False when the device has no such page to open. */
    fun turnOn(): Boolean
    fun turnOff()
}

/** One switch on the device (battery optimisation, a maker's battery saver, autostart) that the hourly check depends on. */
class BackgroundSwitch(
    val id: String,
    val title: String,
    /** What it means while it is allowed. */
    val detail: String,
    /** What goes wrong while it is off, or what to set where the device can't say. */
    val warning: String,
    /** True or false where the device can say; null where its page can only be opened. */
    val allowed: Boolean?,
    /** Opens the device's own box or page for it. */
    val open: () -> Unit,
) {
    companion object {
        const val BATTERY = "battery"
        const val SAVER = "saver"
        const val AUTOSTART = "autostart"
    }
}

/** Everything that differs between Android and the Windows app. */
/** How much of the device's photos Akashic may see: none, the few the person shared (Android 14+), or all. */
enum class PhotoAccess { NONE, SOME, ALL }

/** A photo on the device: its ID there, and the album it is in. */
class DevicePhoto(val id: String, val album: String)

/** A photo being asked for: the picker's title, and where the photo (or null) goes. */
class PhotoAsk(val title: String, val onResult: (PickedFile?) -> Unit)

/** The device's photos, newest first, for the picker pull-up ([com.arkhins.akashic.ui.components.PhotoSheet]). */
interface PhotoLibrary {
    val access: PhotoAccess
    /** Shows the system's box for photo access; [onDone] when it closes, whatever was answered. */
    fun ask(onDone: () -> Unit)
    /** The photo being asked for, while the picker is open. */
    val asking: kotlinx.coroutines.flow.StateFlow<PhotoAsk?>
    fun request(ask: PhotoAsk)
    /** Closes the picker with [file] (null: nothing picked). */
    fun finish(file: PickedFile?)
    /** The device's own gallery app instead. */
    fun system(onResult: (PickedFile?) -> Unit)
    suspend fun recent(limit: Int = 600): List<DevicePhoto>
    suspend fun thumb(id: String, px: Int): androidx.compose.ui.graphics.ImageBitmap?
    suspend fun read(id: String): PickedFile?
}

interface Platform {
    val name: String
    /** A debug build: the vault never auto-locks and remembers its key, so testing isn't blocked by the lock screen. */
    val debugBuild: Boolean
    val files: FileStore
    val clipboard: SecureClipboard
    val biometrics: Biometrics?

    /** Camera QR scanner shown full screen, or null when there is no camera (desktop). */
    val qrScanner: (@Composable (onResult: (String) -> Unit, onClose: () -> Unit) -> Unit)?

    /** Finds a QR code on the screen (desktop: a QR shown in a browser), or null where not offered. */
    val scanScreen: (suspend () -> String?)?

    /** [text] as a QR code to show: its squares row by row, true for a dark one. Null when it can't be made. */
    fun qrGrid(text: String): List<BooleanArray>? = null

    /** Lets the user choose an image and returns the text of the QR code in it. */
    fun pickQrImage(onResult: (QrResult) -> Unit)

    /** Lets the user choose a text or JSON file and returns its contents. */
    fun pickTextFile(onResult: (String?) -> Unit)

    /** Lets the user choose where to save [text] as a file. Reports whether it was saved. */
    fun saveTextFile(suggestedName: String, text: String, onResult: (Boolean) -> Unit)

    /** Lets the user choose any file (a keystore) and returns its name and bytes. */
    fun pickFile(onResult: (PickedFile?) -> Unit)

    /** Lets the user choose a picture (PNG, JPEG, WebP, GIF, BMP or SVG) and returns its name and bytes. */
    fun pickPicture(onResult: (PickedFile?) -> Unit) = pickFile(onResult)

    /** The device's photos for Akashic's own picker; null where pictures come from a file dialog (Windows). */
    val photos: PhotoLibrary? get() = null

    /** A picture from the files, where [pickPicture] opens the gallery: an SVG or a PDF isn't in a gallery. */
    fun pickPictureFile(onResult: (PickedFile?) -> Unit) = pickPicture(onResult)

    /** True where [pickPicture] opens the device's gallery and [pickPictureFile] its files. */
    val hasGallery: Boolean get() = false

    /** Lets the user choose a config file (.env, local.properties, .xcconfig, JSON) and returns its name and bytes. */
    fun pickConfigFile(onResult: (PickedFile?) -> Unit) = pickFile(onResult)

    /** Lets the user choose where to save [bytes] as a file. Reports whether it was saved. */
    fun saveFile(suggestedName: String, bytes: ByteArray, onResult: (Boolean) -> Unit)

    /** Lets the user choose a big file (a zip of source code) to read a part at a time. Null when none was chosen. */
    fun pickBigFile(onResult: (BigFileIn?) -> Unit) = onResult(null)

    /** Lets the user choose where to write a big file a part at a time. Null when they backed out. */
    fun saveBigFile(suggestedName: String, onResult: (BigFileOut?) -> Unit) = onResult(null)

    /** Prints a PDF ([bytes], called [name]) through the device's printing, or null where it can't. */
    val printPdf: ((name: String, bytes: ByteArray) -> Unit)? get() = null
    /**
     * The device's own date picker, opened at [initial] (UTC midnight, or 0 for today); hands back
     * the day picked as UTC midnight. Null where the app draws its own.
     */
    val pickDate: ((initial: Long, onPicked: (Long) -> Unit) -> Unit)? get() = null
    /** Takes one photo with the device's camera app; null where there is no camera to ask. */
    val takePhoto: ((onResult: (PickedFile?) -> Unit) -> Unit)? get() = null

    /** Sends a few lines of text to another app (the Android share sheet), or null where there is none. */
    val shareText: ((title: String, text: String) -> Unit)? get() = null

    /** Sends [bytes] as a file named [name] to another app (the Android share sheet), or null where there is none. */
    val shareFile: ((name: String, bytes: ByteArray) -> Unit)? get() = null

    /** Opens a file in another app that shows its kind (a PDF in a PDF app), letting the user choose which. */
    val openFile: ((name: String, bytes: ByteArray, mime: String) -> Unit)? get() = null

    /** The Firebase project and this app's key in it, or null when the build has no Firebase settings. */
    val firebaseApp: com.arkhins.akashic.sync.FirebaseApp? get() = null

    /**
     * Asks the GitHub CLI on this computer for its sign-in (`gh auth token`). Null where there is
     * no CLI to ask (a phone).
     */
    val ghCli: (suspend () -> com.arkhins.akashic.sync.CliToken)? get() = null

    /** On a computer: the token the Vercel CLI saved at `vercel login`. Null where there's no CLI. */
    val vercelCli: (suspend () -> com.arkhins.akashic.sync.CliToken)? get() = null

    /** HTTPS for Firebase, or null where there's no network code (tests). */
    val http: com.arkhins.akashic.sync.Http? get() = null

    /**
     * Asks the device for a Google account and returns a Google ID token for [clientId]; null when
     * the person backs out. Null here when the platform can't sign in with Google.
     */
    val googleSignIn: (suspend (clientId: String) -> String?)? get() = null

    /**
     * A Google access token for [scopes]: quietly when Google already said yes, else with Google's
     * consent screen when [ask] (null when the person closes it). Null here when the platform can't.
     * [account] null: whichever account Google picks; an email: that account; "": the person
     * chooses one of the device's accounts first.
     */
    val googleAccess: (suspend (scopes: List<String>, ask: Boolean, account: String?) -> String?)? get() = null

    /** The app is on screen and in front. Alerts then show inside the app instead of as notifications. */
    val inFront: Boolean get() = true

    /**
     * Shows a device notification; tapping it opens the app on [open]. Null where the platform has
     * none. [id] replaces an earlier notification with the same id.
     */
    val notify: ((id: Int, title: String, text: String, open: String) -> Unit)? get() = null

    /** True when the device lets Akashic post notifications (Android 13 asks). */
    fun canNotify(): Boolean = notify != null

    /** Asks the device to allow notifications; true when they are allowed afterwards. */
    suspend fun askToNotify(): Boolean = canNotify()

    /** Where the hourly check's sign-ins and watch list are kept; null where the platform has no hourly check. */
    val deviceBox: DeviceBox? get() = null

    /** Starts or stops the device's hourly wake-up for [com.arkhins.akashic.ui.hourlyCheck]; null where there is none. */
    val hourly: ((on: Boolean) -> Unit)? get() = null

    /**
     * The device's own switches that decide whether Akashic may work while it is closed, as they
     * stand now; null where there are none. Reading them is quick, so a page can ask again and again.
     */
    val backgroundSwitches: (() -> List<BackgroundSwitch>)? get() = null

    /** The device's autofill, where Akashic can be it (Android); null elsewhere. */
    val autofill: AutofillSwitch? get() = null

    /** Opens Android's page for choosing the passkey managers (Android 14 and later); null where there is none. */
    val passkeySettings: (() -> Unit)? get() = null

    /**
     * Reads the device's own contacts (Google's, on Android), asking for the Contacts permission first; null
     * where there are none, and the call returns null when the permission isn't given. Read only: nothing is
     * ever written back.
     */
    val readContacts: (suspend () -> List<PhoneContact>?)? get() = null

    /** Starts or stops the device's daily birthday check; null where there is none (Windows checks while open). */
    val birthdays: ((on: Boolean) -> Unit)? get() = null

    /** Material You colours from the wallpaper (Android 12+), or null. */
    val dynamicColors: (@Composable (dark: Boolean) -> ColorScheme)?
}

class PickedFile(val name: String, val bytes: ByteArray)

/** A chosen file read a part at a time, so a big one is never all in memory. Call from a background thread. */
interface BigFileIn {
    val name: String
    /** Its size in bytes, or -1 when the device doesn't say. */
    val size: Long
    /** Fills [buf] as far as the file goes; returns how many bytes, 0 at the end. */
    fun read(buf: ByteArray): Int
    fun close()
}

/** Where a big file is written a part at a time. Call from a background thread. */
interface BigFileOut {
    fun write(bytes: ByteArray)
    fun close()
    /** Closes it and removes what was written: the download didn't finish. */
    fun discard()
}

/** Reads from [read] until [buf] is full or the stream ends. */
fun fillFrom(buf: ByteArray, read: (ByteArray, Int, Int) -> Int): Int {
    var n = 0
    while (n < buf.size) {
        val got = read(buf, n, buf.size - n)
        if (got < 0) break
        n += got
    }
    return n
}

/** A contact read from the device, with its photo as the device keeps it. */
class PhoneContact(val contact: com.arkhins.akashic.vault.ContactItem, val photo: ByteArray?)

sealed interface QrResult {
    data class Found(val text: String) : QrResult
    data object Cancelled : QrResult
    data object NotFound : QrResult
}
